// SPDX-License-Identifier: GPL-3.0-or-later
//! Read the selected window on the private display without spawning a screenshot tool per frame.

use std::fs::File;
use std::os::fd::{AsFd, BorrowedFd};
use std::os::unix::fs::FileExt;

use wayland_client::globals::{GlobalListContents, registry_queue_init};
use wayland_client::protocol::{wl_buffer, wl_output, wl_registry, wl_shm, wl_shm_pool};
use wayland_client::{Connection, Dispatch, EventQueue, QueueHandle, WEnum, delegate_noop};
use wayland_protocols_wlr::screencopy::v1::client::{
    zwlr_screencopy_frame_v1 as frame, zwlr_screencopy_manager_v1 as manager,
};

use super::{WindowInfo, capture_origin};
use crate::Result;

#[derive(Clone, Copy, PartialEq, Eq)]
struct Layout {
    format: WEnum<wl_shm::Format>,
    width: u32,
    height: u32,
    stride: u32,
}

#[derive(Default)]
struct Events {
    output: String,
    layout: Option<Layout>,
    inverted: bool,
    ready: bool,
    failed: bool,
}

impl Dispatch<wl_registry::WlRegistry, GlobalListContents> for Events {
    fn event(
        _: &mut Self,
        _: &wl_registry::WlRegistry,
        _: wl_registry::Event,
        _: &GlobalListContents,
        _: &Connection,
        _: &QueueHandle<Self>,
    ) {
    }
}
delegate_noop!(Events: ignore manager::ZwlrScreencopyManagerV1);
delegate_noop!(Events: ignore wl_shm::WlShm);
delegate_noop!(Events: ignore wl_shm_pool::WlShmPool);
delegate_noop!(Events: ignore wl_buffer::WlBuffer);

impl Dispatch<wl_output::WlOutput, ()> for Events {
    fn event(
        state: &mut Self,
        _: &wl_output::WlOutput,
        event: wl_output::Event,
        (): &(),
        _: &Connection,
        _: &QueueHandle<Self>,
    ) {
        if let wl_output::Event::Name { name } = event {
            state.output = name;
        }
    }
}

impl Dispatch<frame::ZwlrScreencopyFrameV1, ()> for Events {
    fn event(
        state: &mut Self,
        _: &frame::ZwlrScreencopyFrameV1,
        event: frame::Event,
        (): &(),
        _: &Connection,
        _: &QueueHandle<Self>,
    ) {
        #[expect(
            clippy::wildcard_enum_match_arm,
            reason = "The v1 copy does not use damage notifications or DMA buffers"
        )]
        match event {
            frame::Event::Buffer {
                format,
                width,
                height,
                stride,
            } => {
                state.layout = Some(Layout {
                    format,
                    width,
                    height,
                    stride,
                });
            }
            frame::Event::Flags {
                flags: WEnum::Value(flags),
            } => {
                state.inverted = flags.contains(frame::Flags::YInvert);
            }
            frame::Event::Ready { .. } => state.ready = true,
            frame::Event::Failed => state.failed = true,
            _ => {}
        }
    }
}

/// One shared-memory buffer per session. The compositor finishes each copy before the next request.
struct Buffer {
    layout: Layout,
    file: File,
    handle: wl_buffer::WlBuffer,
    bytes: Vec<u8>,
    rgb: Vec<u8>,
    blue_first: bool,
}

impl Buffer {
    fn new(layout: Layout, shm: &wl_shm::WlShm, queue: &QueueHandle<Events>) -> Result<Self> {
        let Layout {
            width,
            height,
            stride,
            ..
        } = layout;
        let (WEnum::Value(format), Some(size)) = (layout.format, stride.checked_mul(height)) else {
            return Err("Invalid Wayland frame buffer".into());
        };
        #[expect(
            clippy::wildcard_enum_match_arm,
            reason = "Only accept the two supported 32-bit pixel layouts"
        )]
        let blue_first = match format {
            wl_shm::Format::Argb8888 | wl_shm::Format::Xrgb8888 => true,
            wl_shm::Format::Abgr8888 | wl_shm::Format::Xbgr8888 => false,
            _ => return Err(format!("Unsupported Wayland frame format {format:?}").into()),
        };
        let file = tempfile::tempfile_in(std::env::var("XDG_RUNTIME_DIR")?)?;
        file.set_len(size.into())?;
        let pool = shm.create_pool(file.as_fd(), size.try_into()?, queue, ());
        let handle = pool.create_buffer(
            0,
            width.try_into()?,
            height.try_into()?,
            stride.try_into()?,
            format,
            queue,
            (),
        );
        pool.destroy();
        Ok(Self {
            layout,
            handle,
            file,
            blue_first,
            bytes: vec![0; usize::try_from(size)?],
            rgb: vec![0; usize::try_from(width.div_ceil(2) * height.div_ceil(2) * 3)?],
        })
    }

    fn pixels(&mut self, inverted: bool) -> Result<&[u8]> {
        self.file.read_exact_at(&mut self.bytes, 0)?;
        let width = usize::try_from(self.layout.width)?;
        let height = usize::try_from(self.layout.height)?;
        let stride = usize::try_from(self.layout.stride)?;
        // Sample every other pixel. At the lab's GUI scale of two this keeps one
        // exact RGB triple per sprite pixel, including the hotbar selection.
        for (y, dest) in self.rgb.chunks_exact_mut(width.div_ceil(2) * 3).enumerate() {
            let row = if inverted { height - 1 - y * 2 } else { y * 2 };
            let src = &self.bytes[row * stride..row * stride + width * 4];
            for (rgb, pixel) in dest.chunks_exact_mut(3).zip(src.chunks_exact(4).step_by(2)) {
                let [a, b, c, _] = u32::from_ne_bytes(pixel.try_into()?).to_le_bytes();
                rgb.copy_from_slice(&if self.blue_first {
                    [c, b, a]
                } else {
                    [a, b, c]
                });
            }
        }
        Ok(&self.rgb)
    }
}

pub(super) struct Frames {
    queue: EventQueue<Events>,
    events: Events,
    output: wl_output::WlOutput,
    manager: manager::ZwlrScreencopyManagerV1,
    shm: wl_shm::WlShm,
    buffer: Option<Buffer>,
    x: i32,
    y: i32,
    width: u16,
    height: u16,
}

impl Frames {
    pub(super) fn new(window: &WindowInfo) -> Result<Self> {
        let (x, y) = capture_origin(window)?;
        let connection = Connection::connect_to_env()?;
        let (globals, mut queue) = registry_queue_init::<Events>(&connection)?;
        let qh = queue.handle();
        let mut events = Events::default();
        let target = globals.bind(&qh, 4..=4, ())?;
        let shm = globals.bind(&qh, 1..=1, ())?;
        // v1 always offers wl_shm, even on a GPU-backed compositor.
        let manager = globals.bind(&qh, 1..=1, ())?;
        queue.roundtrip(&mut events)?;
        if events.output != window.output {
            return Err("Control requires the window on the private Wayland output".into());
        }
        Ok(Self {
            queue,
            events,
            output: target,
            manager,
            shm,
            buffer: None,
            x,
            y,
            width: window.width,
            height: window.height,
        })
    }

    fn dispatch(&mut self, wait: &mut impl FnMut(BorrowedFd<'_>) -> Result<()>) -> Result<()> {
        self.queue.flush()?;
        if let Some(guard) = self.queue.prepare_read() {
            wait(guard.connection_fd())?;
            guard.read()?;
        }
        self.queue.dispatch_pending(&mut self.events)?;
        if self.events.failed {
            return Err("Wayland could not capture the control window".into());
        }
        Ok(())
    }

    pub(super) fn next(
        &mut self,
        mut wait: impl FnMut(BorrowedFd<'_>) -> Result<()>,
    ) -> Result<&[u8]> {
        self.events.ready = false;
        self.events.inverted = false;
        self.events.layout = None;
        let frame = self.manager.capture_output_region(
            0,
            &self.output,
            self.x,
            self.y,
            self.width.into(),
            self.height.into(),
            &self.queue.handle(),
            (),
        );
        let layout = loop {
            self.dispatch(&mut wait)?;
            if let Some(layout) = self.events.layout {
                break layout;
            }
        };
        if layout.width != u32::from(self.width)
            || layout.height != u32::from(self.height)
            || layout.stride < layout.width * 4
        {
            return Err("The compositor clipped or resized the control window".into());
        }
        let buffer = match &mut self.buffer {
            Some(buffer) if buffer.layout != layout => {
                return Err("Wayland frame layout changed".into());
            }
            Some(buffer) => buffer,
            None => self
                .buffer
                .insert(Buffer::new(layout, &self.shm, &self.queue.handle())?),
        };
        frame.copy(&buffer.handle);
        while !self.events.ready {
            self.dispatch(&mut wait)?;
        }
        frame.destroy();
        self.buffer
            .as_mut()
            .ok_or("Missing Wayland frame")?
            .pixels(self.events.inverted)
    }
}
