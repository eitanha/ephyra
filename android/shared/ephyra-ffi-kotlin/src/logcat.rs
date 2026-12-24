use std::{
    ffi::{CString, c_char, c_int},
    io,
};

const INFO: c_int = 4;

#[link(name = "log")]
unsafe extern "C" {
    fn __android_log_write(priority: c_int, tag: *const c_char, text: *const c_char) -> c_int;
}

/// Android's own log. Every line says its level itself, so all of them are written as information
pub struct Logcat;

impl io::Write for Logcat {
    fn write(&mut self, line: &[u8]) -> io::Result<usize> {
        let text = CString::new(line.trim_ascii_end())?;

        // SAFETY: both texts end with a zero, and Android copies them before it returns
        unsafe { __android_log_write(INFO, c"ephyra".as_ptr(), text.as_ptr()) };
        Ok(line.len())
    }

    fn flush(&mut self) -> io::Result<()> {
        Ok(())
    }
}
