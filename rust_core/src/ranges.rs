//! Which worker downloads which bytes. Pure bookkeeping behind one lock: no I/O and no awaits.
//!
//! Every byte belongs to exactly one [`Range`]. A worker without work takes a free range, takes over a stalled one,
//! or splits the largest one still being downloaded, so no connection is idle while another has much left to do.

use crate::database::ChunkRow;
use std::time::{Duration, Instant};
use tokio_util::sync::CancellationToken;

/// Below this, more connections cost more in handshakes than they gain.
const MIN_RANGE_BYTES: u64 = 512 * 1024;
/// A worker that received nothing for this long loses its range to an idle one. The time doubles with every takeover,
/// so a server that is only slow to answer gets the time it needs.
const STALL_AFTER: Duration = Duration::from_secs(5);

struct Owner {
    worker: usize,
    /// Cancelled when another worker takes the range over, which also ends a read that hangs.
    lost: CancellationToken,
}

/// Bytes `start..=end`. `offset` is the next byte to write; `claimed` is ahead of it only while a write is running.
struct Range {
    start: u64,
    end: u64,
    offset: u64,
    claimed: u64,
    owner: Option<Owner>,
    /// Failed attempts since the last byte. Kept here so that a takeover does not reset it.
    failures: u32,
    /// When the owner last received something, or when its planned wait ends.
    active_at: Instant,
    /// How long the owner may stay quiet.
    patience: Duration,
}

impl Range {
    fn left(&self) -> u64 {
        (self.end + 1).saturating_sub(self.claimed)
    }

    fn own(&mut self, worker: usize) -> CancellationToken {
        let lost = CancellationToken::new();
        self.owner = Some(Owner { worker, lost: lost.clone() });
        self.active_at = Instant::now();
        lost
    }
}

pub(crate) enum Next {
    /// Download this range; stop when the token is cancelled.
    Range(usize, CancellationToken),
    /// Nothing to do right now, but another worker may still fail or stall.
    Wait,
    Done,
}

pub(crate) struct Ranges {
    list: Vec<Range>,
    pub workers: usize,
    /// When any worker last received something, or when a wait the server asked for ends.
    last_byte: Instant,
}

impl Ranges {
    pub fn new(rows: &[ChunkRow]) -> Self {
        let now = Instant::now();
        let list = rows
            .iter()
            .map(|r| Range { start: r.start, end: r.end, offset: r.offset, claimed: r.offset, owner: None, failures: 0, active_at: now, patience: STALL_AFTER })
            .collect();
        Self { list, workers: 0, last_byte: now }
    }

    /// Work for `worker`. Ranges are split only while both halves keep at least `min_split` bytes.
    pub fn next(&mut self, worker: usize, min_split: u64) -> Next {
        let free = self.list.iter().position(|r| r.owner.is_none() && r.left() > 0);
        // A running write ends by itself, so only a range without one can be taken over.
        let stalled = || self.list.iter().position(|r| r.left() > 0 && r.claimed == r.offset && r.active_at.elapsed() >= r.patience);
        if let Some(idx) = free.or_else(stalled) {
            if let Some(owner) = &self.list[idx].owner {
                owner.lost.cancel();
                self.list[idx].patience *= 2;
            }
            return Next::Range(idx, self.list[idx].own(worker));
        }
        let Some((idx, left)) = self.list.iter().map(Range::left).enumerate().max_by_key(|(_, left)| *left).filter(|(_, left)| *left > 0) else {
            // A last write may still be running.
            return if self.is_complete() { Next::Done } else { Next::Wait };
        };
        if left / 2 < min_split.max(MIN_RANGE_BYTES / 2) {
            return Next::Wait;
        }
        let victim = &mut self.list[idx];
        let (middle, end) = (victim.claimed + left / 2, victim.end);
        victim.end = middle - 1;
        let mut half = Range { start: middle, end, offset: middle, claimed: middle, owner: None, failures: 0, active_at: Instant::now(), patience: STALL_AFTER };
        let lost = half.own(worker);
        self.list.push(half);
        Next::Range(self.list.len() - 1, lost)
    }

    /// True while another worker would find something to do.
    pub fn has_work(&self, min_split: u64) -> bool {
        self.list.iter().any(|r| r.left() > 0 && (r.owner.is_none() || r.left() / 2 >= min_split.max(MIN_RANGE_BYTES / 2)))
    }

    /// Next byte to fetch and last byte of a range, or `None` when it is finished or no longer belongs to `worker`.
    pub fn rest(&self, idx: usize, worker: usize) -> Option<(u64, u64)> {
        let range = &self.list[idx];
        (range.owner.as_ref()?.worker == worker && range.left() > 0).then_some((range.offset, range.end))
    }

    /// Reserves up to `len` bytes to write at the returned offset. The range may have been split or taken over since
    /// the bytes were requested; then fewer of them, or none, still belong to `worker`.
    pub fn claim(&mut self, idx: usize, worker: usize, len: usize) -> Option<(u64, usize)> {
        let (offset, _) = self.rest(idx, worker)?;
        let range = &mut self.list[idx];
        let take = len.min(usize::try_from(range.left()).unwrap_or(usize::MAX));
        range.claimed += take as u64;
        Some((offset, take))
    }

    /// The claimed bytes are written.
    pub fn written(&mut self, idx: usize) {
        let range = &mut self.list[idx];
        range.offset = range.claimed;
        range.failures = 0;
        range.patience = STALL_AFTER;
        range.active_at = Instant::now();
        self.last_byte = Instant::now();
    }

    /// The claimed bytes could not be written.
    pub fn unclaim(&mut self, idx: usize) {
        self.list[idx].claimed = self.list[idx].offset;
    }

    /// Counts a failed attempt and returns how many there were in a row.
    pub fn failed(&mut self, idx: usize) -> u32 {
        self.list[idx].failures += 1;
        self.list[idx].failures
    }

    /// The owner waits on purpose, so the range is not stalled until that time is over. When the server `asked` for
    /// it, that is no outage either.
    pub fn waits(&mut self, idx: usize, wait: Duration, asked: bool) {
        let until = Instant::now() + wait;
        self.list[idx].active_at = until;
        if asked {
            self.last_byte = self.last_byte.max(until);
        }
    }

    /// How long nothing has arrived on any connection.
    pub fn quiet_for(&self) -> Duration {
        self.last_byte.elapsed()
    }

    /// Leaves the range to the other workers so that the caller can stop. False for the last worker, which must go on.
    pub fn give_back(&mut self, idx: usize, worker: usize) -> bool {
        if self.workers <= 1 {
            return false;
        }
        if self.list[idx].owner.as_ref().is_some_and(|o| o.worker == worker) {
            self.list[idx].owner = None;
        }
        self.workers -= 1;
        true
    }

    pub fn downloaded(&self) -> u64 {
        self.list.iter().map(|r| r.offset - r.start).sum()
    }

    pub fn is_complete(&self) -> bool {
        self.list.iter().all(|r| r.offset > r.end)
    }

    pub fn rows(&self) -> Vec<ChunkRow> {
        self.list.iter().map(|r| ChunkRow { start: r.start, end: r.end, offset: r.offset }).collect()
    }
}

/// Files below this use one connection. They finish before more would pay off, and every range that is split cuts off a
/// response whose bytes are already on their way: a 2.7 MB file cost 4.2 MB of data.
const SMALL_FILE_BYTES: u64 = 10 * 1024 * 1024;

/// How many of the `wanted` connections a file of `total` bytes may use.
pub(crate) fn connections_for(total: u64, wanted: usize) -> usize {
    if total < SMALL_FILE_BYTES { 1 } else { wanted }
}

/// One range per connection; `next` splits them further once connections run out of work.
pub(crate) fn plan(total: u64, connections: usize) -> Vec<ChunkRow> {
    let n = (connections as u64).min(total / MIN_RANGE_BYTES).max(1);
    let size = total / n;
    (0..n)
        .map(|i| {
            let start = i * size;
            let end = if i == n - 1 { total - 1 } else { start + size - 1 };
            ChunkRow { start, end, offset: start }
        })
        .collect()
}

/// Decides how many connections to open. It starts with the usual number and adds more only while that makes the
/// download faster, so a slow phone or line is not loaded with connections that gain nothing.
pub(crate) struct Ramp {
    limit: usize,
    best_speed: f64,
    settled: bool,
    refused_at: Option<Instant>,
}

impl Ramp {
    pub const START: usize = 8;
    const STEP: usize = 4;
    const MIN_GAIN: f64 = 1.1;
    /// After the server refused connections, wait this long before trying one more.
    const REGROW_AFTER: Duration = Duration::from_secs(15);

    pub fn new(limit: usize) -> Self {
        Self { limit, best_speed: 0.0, settled: false, refused_at: None }
    }

    /// Called about twice a second. `workers` are running, `speed` is what they achieved since the last call, and
    /// `refused` tells whether the server turned one away since then. Returns how many workers to add.
    pub fn step(&mut self, workers: usize, speed: f64, refused: bool, now: Instant) -> usize {
        if refused {
            self.refused_at = Some(now);
            return 0;
        }
        let room = self.limit.saturating_sub(workers);
        if let Some(at) = self.refused_at {
            if now.duration_since(at) < Self::REGROW_AFTER {
                return 0;
            }
            self.refused_at = Some(now);
            return room.min(1);
        }
        if self.settled || room == 0 || speed <= 0.0 {
            return 0;
        }
        if speed < self.best_speed * Self::MIN_GAIN {
            self.settled = true;
            return 0;
        }
        self.best_speed = speed;
        room.min(Self::STEP)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const MB: u64 = 1024 * 1024;

    fn covers_every_byte_once(rows: &[ChunkRow], total: u64) {
        let mut rows = rows.to_vec();
        rows.sort_by_key(|r| r.start);
        assert_eq!(rows[0].start, 0);
        assert_eq!(rows.last().unwrap().end, total - 1);
        for pair in rows.windows(2) {
            assert_eq!(pair[0].end + 1, pair[1].start);
        }
    }

    fn take(ranges: &mut Ranges, worker: usize) -> (usize, CancellationToken) {
        match ranges.next(worker, 0) {
            Next::Range(idx, lost) => (idx, lost),
            _ => panic!("no work"),
        }
    }

    #[test]
    fn plan_covers_every_byte_once() {
        for (total, connections) in [(1u64, 8), (MIN_RANGE_BYTES * 3 + 7, 8), (10 * MB + 1, 16), (5_000_000, 1), (4 << 30, 8)] {
            let rows = plan(total, connections);
            covers_every_byte_once(&rows, total);
            assert!(rows.len() <= connections);
        }
        assert_eq!(plan(MIN_RANGE_BYTES * 3 + 7, 8).len(), 3);
        assert_eq!(plan(1, 8).len(), 1);
    }

    #[test]
    fn an_idle_worker_splits_the_largest_range_beyond_the_bytes_being_written() {
        let total = 10 * MB;
        let mut ranges = Ranges::new(&plan(total, 1));
        let (first, _) = take(&mut ranges, 1);
        assert_eq!(ranges.claim(first, 1, MB as usize), Some((0, MB as usize)));
        let (second, _) = take(&mut ranges, 2);
        assert_ne!(first, second);
        // 1 MiB is being written, so the other 9 are shared.
        assert_eq!(ranges.rest(second, 2), Some((MB + 9 * MB / 2, total - 1)));
        ranges.written(first);
        assert_eq!(ranges.rest(first, 1), Some((MB, MB + 9 * MB / 2 - 1)));
        covers_every_byte_once(&ranges.rows(), total);
        // The first worker asked for all 10 MiB; it may only write up to the split.
        let (_, taken) = ranges.claim(first, 1, 100 * MB as usize).unwrap();
        assert_eq!(taken as u64, 9 * MB / 2);
        ranges.written(first);
        assert_eq!(ranges.claim(first, 1, 1), None);
    }

    #[test]
    fn small_rests_are_not_split_and_the_idle_worker_waits() {
        let mut ranges = Ranges::new(&plan(MIN_RANGE_BYTES - 1, 1));
        let (idx, _) = take(&mut ranges, 1);
        assert!(matches!(ranges.next(2, 0), Next::Wait));
        ranges.claim(idx, 1, MB as usize).unwrap();
        assert!(matches!(ranges.next(2, 0), Next::Wait), "the last write still runs");
        ranges.written(idx);
        assert!(matches!(ranges.next(2, 0), Next::Done));

        let mut fast = Ranges::new(&plan(10 * MB, 1));
        take(&mut fast, 1);
        assert!(matches!(fast.next(2, 6 * MB), Next::Wait), "not worth a new connection at this speed");
    }

    #[test]
    fn a_stalled_range_moves_to_the_idle_worker_and_keeps_its_failures() {
        let mut ranges = Ranges::new(&plan(MIN_RANGE_BYTES - 1, 1));
        let (idx, lost) = take(&mut ranges, 1);
        assert_eq!(ranges.failed(idx), 1);
        ranges.list[idx].active_at = Instant::now().checked_sub(STALL_AFTER).unwrap();
        let (taken, _) = take(&mut ranges, 2);
        assert_eq!(taken, idx);
        assert!(lost.is_cancelled());
        assert_eq!(ranges.claim(idx, 1, 10), None, "the old worker must not write any more");
        assert_eq!(ranges.failed(idx), 2);
        ranges.list[idx].active_at = Instant::now().checked_sub(STALL_AFTER).unwrap();
        assert!(matches!(ranges.next(1, 0), Next::Wait), "the second owner gets more time");
        ranges.waits(idx, Duration::from_secs(30), true);
        assert_eq!(ranges.quiet_for(), Duration::ZERO);
        assert!(matches!(ranges.next(1, 0), Next::Wait), "a planned wait is not a stall");
    }

    #[test]
    fn connections_grow_while_that_helps_and_come_back_slowly_after_a_refusal() {
        let start = Instant::now();
        let mut ramp = Ramp::new(16);
        assert_eq!(ramp.step(4, 0.0, false, start), 0, "nothing arrived yet");
        assert_eq!(ramp.step(4, 10e6, false, start), 4);
        assert_eq!(ramp.step(8, 18e6, false, start), 4);
        assert_eq!(ramp.step(12, 18.5e6, false, start), 0, "4 more gained nothing");
        assert_eq!(ramp.step(12, 40e6, false, start), 0, "and it stays that way");

        let mut limited = Ramp::new(8);
        assert_eq!(limited.step(6, 10e6, false, start), 2, "never above the limit");
        assert_eq!(limited.step(3, 10e6, true, start), 0);
        assert_eq!(limited.step(3, 90e6, false, start + Duration::from_secs(5)), 0);
        assert_eq!(limited.step(3, 90e6, false, start + Ramp::REGROW_AFTER), 1);
        assert_eq!(limited.step(4, 90e6, false, start + Ramp::REGROW_AFTER), 0);
    }
}
