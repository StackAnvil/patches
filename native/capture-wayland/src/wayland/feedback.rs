// SPDX-License-Identifier: GPL-3.0-or-later
//! One private input connection owns one bounded control session. Only one
//! frame is in flight, so an old decision can never queue behind a new one.

use std::io::{Read, Write};
use std::os::fd::{AsFd, BorrowedFd};
use std::os::unix::net::{UnixListener, UnixStream};
use std::time::{Duration, Instant};

use rustix::event::{PollFd, PollFlags, poll};
use serde::Deserialize;

use super::{Input, Signals, WindowInfo, frames::Frames, window};
use crate::{
    Result,
    command::{Button, TimelineInput},
};

// Losing three 50 ms decisions must release the controls even if the caller
// stays connected, e.g. when a test process is paused by its debugger.
const WATCHDOG: Duration = Duration::from_millis(150);

#[derive(Debug, Deserialize, PartialEq, Eq)]
#[serde(deny_unknown_fields, rename_all = "camelCase")]
pub(super) struct Session {
    window: u64,
    fps: u16,
    duration_ms: u64,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Decision {
    frame: u32,
    #[serde(default)]
    hold: Vec<String>,
    #[serde(default)]
    look: [i16; 2],
}

impl Decision {
    fn apply(&self, input: &mut Input) -> Result<()> {
        let [dx, dy] = self.look;
        if dx.unsigned_abs() > 2000 || dy.unsigned_abs() > 2000 || self.hold.len() > 10 {
            return Err("Invalid control state".into());
        }
        let mut keys = Vec::new();
        let mut buttons = Vec::new();
        for target in &self.hold {
            match TimelineInput::parse(target)? {
                TimelineInput::Button(button) => {
                    if buttons.contains(&button) {
                        return Err("Duplicate held button".into());
                    }
                    buttons.push(button);
                }
                TimelineInput::Key(key) => {
                    let code = input.keycode(&key)?;
                    if keys.contains(&code) || keys.len() == 8 {
                        return Err("Duplicate or too many held keys".into());
                    }
                    keys.push(code);
                }
            }
        }
        for code in input.keys.clone() {
            if !keys.contains(&code) {
                input.release_key(code)?;
            }
        }
        for button in [Button::Left, Button::Right, Button::Middle] {
            match (
                input.buttons.contains(&Input::button_code(button)),
                buttons.contains(&button),
            ) {
                (true, false) => input.release_button(button)?,
                (false, true) => input.button(button)?,
                _ => {}
            }
        }
        for code in keys {
            if !input.keys.contains(&code) {
                input.press_key(code)?;
            }
        }
        if dx != 0 || dy != 0 {
            input.look(dx, dy)?;
        }
        Ok(())
    }
}

struct Link<'a> {
    listener: &'a UnixListener,
    peer: &'a UnixStream,
    signals: &'a Signals,
    deadline: Instant,
    end: Instant,
}

impl Link<'_> {
    fn remaining(&self) -> Result<Duration> {
        self.signals.check()?;
        self.deadline
            .checked_duration_since(Instant::now())
            .ok_or_else(|| self.timeout().into())
    }

    fn timeout(&self) -> &'static str {
        if self.deadline == self.end {
            "Control session reached its time limit"
        } else {
            "Control frame timed out"
        }
    }

    /// Abort on another input request without consuming it. The service will
    /// handle it normally after releasing the session's keys and buttons.
    fn wait(&self, fd: BorrowedFd<'_>, events: PollFlags, until: Instant) -> Result<()> {
        let timeout = self
            .remaining()?
            .min(until.saturating_duration_since(Instant::now()));
        let mut fds = [
            PollFd::new(self.listener, PollFlags::IN),
            PollFd::new(self.peer, PollFlags::empty()),
            PollFd::from_borrowed_fd(fd, events),
        ];
        let count = poll(&mut fds, Some(&timeout.try_into()?))?;
        self.remaining()?;
        if !fds[0].revents().is_empty() {
            return Err("Control interrupted by another input request".into());
        }
        if !fds[1].revents().is_empty() {
            return Err("Control caller disconnected".into());
        }
        if !events.is_empty() && count == 0 {
            return Err(self.timeout().into());
        }
        Ok(())
    }

    fn send(&self, mut bytes: &[u8]) -> Result<()> {
        while !bytes.is_empty() {
            self.remaining()?;
            match (&*self.peer).write(bytes) {
                Ok(0) => return Err("Control caller disconnected".into()),
                Ok(sent) => bytes = &bytes[sent..],
                Err(error) if error.kind() == std::io::ErrorKind::WouldBlock => {
                    self.wait(self.peer.as_fd(), PollFlags::OUT, self.deadline)?;
                }
                Err(error) => return Err(error.into()),
            }
        }
        Ok(())
    }

    fn decision(&self, frame: u32) -> Result<Option<Decision>> {
        let mut line = [0; 1024];
        let mut used = 0;
        while used < line.len() {
            self.wait(self.peer.as_fd(), PollFlags::IN, self.deadline)?;
            let read = (&*self.peer).read(&mut line[used..])?;
            if read == 0 {
                return Err("Control caller disconnected".into());
            }
            used += read;
            if line[..used].ends_with(b"\n") {
                let decision: Option<Decision> = serde_json::from_slice(&line[..used])?;
                if decision
                    .as_ref()
                    .is_some_and(|update| update.frame != frame)
                {
                    return Err("Decision for the wrong frame".into());
                }
                return Ok(decision);
            }
        }
        Err("Control response too long".into())
    }
}

impl Session {
    fn check_window(&self, selected: &WindowInfo) -> Result<()> {
        if !window(self.window)?.same_surface(selected) {
            return Err("Control window changed or lost focus".into());
        }
        Ok(())
    }

    pub(super) fn run(
        self,
        listener: &UnixListener,
        stream: &UnixStream,
        signals: &Signals,
        input: &mut Input,
    ) -> Result<()> {
        if !(30..=60).contains(&self.fps) || !(1..=10_000).contains(&self.duration_ms) {
            return Err("Control requires 30 to 60 FPS and a duration of 1 to 10000 ms".into());
        }
        let selected = window(self.window)?;
        if !selected.focused {
            return Err("Focus the control window before starting".into());
        }
        let mut frames = Frames::new(&selected)?;
        stream.set_nonblocking(true)?;
        let interval = Duration::from_secs(1) / u32::from(self.fps);
        let start = Instant::now();
        let end = start + Duration::from_millis(self.duration_ms);
        let mut next = start;
        let mut latency = 0;
        for frame in 1_u32.. {
            let link = Link {
                listener,
                peer: stream,
                signals,
                deadline: end.min(Instant::now() + WATCHDOG),
                end,
            };
            link.wait(stream.as_fd(), PollFlags::empty(), next)?;
            let pixels = frames.next(|fd| link.wait(fd, PollFlags::IN, link.deadline))?;
            self.check_window(&selected)?;
            let captured = Instant::now();
            let header = serde_json::json!({
                "frame":frame, "timeUs":captured.duration_since(start).as_micros(), "latencyUs":latency,
                "width":selected.width.div_ceil(2), "height":selected.height.div_ceil(2),
            });
            link.send(format!("{header}\n").as_bytes())?;
            link.send(pixels)?;
            let Some(decision) = link.decision(frame)? else {
                return Ok(());
            };
            self.check_window(&selected)?;
            link.remaining()?;
            decision.apply(input)?;
            latency = captured.elapsed().as_micros();
            next = (next + interval).max(Instant::now());
        }
        Ok(())
    }
}
