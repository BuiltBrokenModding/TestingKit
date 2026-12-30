package com.builtbroken.mc.testing.gameview;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link WindowSystem} on top of user32.dll. Window handles are passed as 64
 * bit integers.
 */
class Win32WindowSystem implements WindowSystem
{

	private static final int GWL_STYLE = -16;
	private static final int GA_ROOT = 2;
	private static final int SW_HIDE = 0;
	private static final int SW_SHOW = 5;
	private static final int WM_CLOSE = 0x0010;
	private static final int SWP_NOZORDER = 0x0004;
	private static final int SWP_NOACTIVATE = 0x0010;
	private static final int SWP_FRAMECHANGED = 0x0020;
	private static final int SWP_ASYNCWINDOWPOS = 0x4000;
	private static final int VK_LBUTTON = 1;
	private static final int VK_RBUTTON = 2;
	private static final int KEY_DOWN_OR_PRESSED = 0x8001;
	private static final int TITLE_CAPACITY = 256;
	private static final int GUI_THREAD_INFO_SIZE = 72;
	private static final int GUI_THREAD_INFO_FOCUS_OFFSET = 16;
	private static final StructLayout POINT = MemoryLayout.structLayout(JAVA_INT, JAVA_INT);
	private static final int RECT_SIZE = 16;
	private static final int RECT_RIGHT_OFFSET = 8;
	private static final int RECT_BOTTOM_OFFSET = 12;

	private final Linker linker = Linker.nativeLinker();
	private final SymbolLookup user32 = SymbolLookup.libraryLookup("user32", Arena.global());
	private final SymbolLookup kernel32 = SymbolLookup.libraryLookup("kernel32", Arena.global());

	private final MethodHandle findWindowEx = function("FindWindowExW", JAVA_LONG, JAVA_LONG, JAVA_LONG, ADDRESS,
			ADDRESS);
	private final MethodHandle isWindow = function("IsWindow", JAVA_INT, JAVA_LONG);
	private final MethodHandle isWindowVisible = function("IsWindowVisible", JAVA_INT, JAVA_LONG);
	private final MethodHandle getWindowText = function("GetWindowTextW", JAVA_INT, JAVA_LONG, ADDRESS, JAVA_INT);
	private final MethodHandle getWindowLongPtr = function("GetWindowLongPtrW", JAVA_LONG, JAVA_LONG, JAVA_INT);
	private final MethodHandle setWindowLongPtr = function("SetWindowLongPtrW", JAVA_LONG, JAVA_LONG, JAVA_INT,
			JAVA_LONG);
	private final MethodHandle setParent = function("SetParent", JAVA_LONG, JAVA_LONG, JAVA_LONG);
	private final MethodHandle setWindowPos = function("SetWindowPos", JAVA_INT, JAVA_LONG, JAVA_LONG, JAVA_INT,
			JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT);
	private final MethodHandle showWindowAsync = function("ShowWindowAsync", JAVA_INT, JAVA_LONG, JAVA_INT);
	private final MethodHandle postMessage = function("PostMessageW", JAVA_INT, JAVA_LONG, JAVA_INT, JAVA_LONG,
			JAVA_LONG);
	private final MethodHandle getClientRect = function("GetClientRect", JAVA_INT, JAVA_LONG, ADDRESS);
	private final MethodHandle getAsyncKeyState = function("GetAsyncKeyState", JAVA_SHORT, JAVA_INT);
	private final MethodHandle getCursorPos = function("GetCursorPos", JAVA_INT, ADDRESS);
	private final MethodHandle windowFromPoint = function("WindowFromPoint", JAVA_LONG, POINT);
	private final MethodHandle getAncestor = function("GetAncestor", JAVA_LONG, JAVA_LONG, JAVA_INT);
	private final MethodHandle getWindowThreadProcessId = function("GetWindowThreadProcessId", JAVA_INT, JAVA_LONG,
			ADDRESS);
	private final MethodHandle getGuiThreadInfo = function("GetGUIThreadInfo", JAVA_INT, JAVA_INT, ADDRESS);
	private final MethodHandle attachThreadInput = function("AttachThreadInput", JAVA_INT, JAVA_INT, JAVA_INT,
			JAVA_INT);
	private final MethodHandle setFocus = function("SetFocus", JAVA_LONG, JAVA_LONG);
	private final MethodHandle getCurrentThreadId = linker.downcallHandle(kernel32.findOrThrow("GetCurrentThreadId"),
			FunctionDescriptor.of(JAVA_INT));

	@Override
	public List<Long> windowsOfClass(String className)
	{
		try (Arena arena = Arena.ofConfined())
		{
			final MemorySegment name = arena.allocateFrom(className, StandardCharsets.UTF_16LE);
			final List<Long> found = new ArrayList<>();
			long window = 0;
			do
			{
				window = (long) call(findWindowEx, 0L, window, name, MemorySegment.NULL);
				if (window != 0)
				{
					found.add(window);
				}
			} while (window != 0);
			return found;
		}
	}

	@Override
	public boolean exists(long window)
	{
		return (int) call(isWindow, window) != 0;
	}

	@Override
	public boolean isVisible(long window)
	{
		return (int) call(isWindowVisible, window) != 0;
	}

	@Override
	public String title(long window)
	{
		try (Arena arena = Arena.ofConfined())
		{
			final MemorySegment buffer = arena.allocate((long) TITLE_CAPACITY * Character.BYTES);
			call(getWindowText, window, buffer, TITLE_CAPACITY);
			return buffer.getString(0, StandardCharsets.UTF_16LE);
		}
	}

	@Override
	public long style(long window)
	{
		return (long) call(getWindowLongPtr, window, GWL_STYLE);
	}

	@Override
	public void setStyle(long window, long style)
	{
		call(setWindowLongPtr, window, GWL_STYLE, style);
	}

	@Override
	public void setParent(long window, long parent)
	{
		call(setParent, window, parent);
	}

	@Override
	public void place(long window, int x, int y, int width, int height)
	{
		call(setWindowPos, window, 0L, x, y, width, height,
				SWP_NOZORDER | SWP_NOACTIVATE | SWP_FRAMECHANGED | SWP_ASYNCWINDOWPOS);
	}

	@Override
	public int[] clientSize(long window)
	{
		try (Arena arena = Arena.ofConfined())
		{
			final MemorySegment rect = arena.allocate(RECT_SIZE, Integer.BYTES);
			call(getClientRect, window, rect);
			return new int[]
			{rect.get(JAVA_INT, RECT_RIGHT_OFFSET), rect.get(JAVA_INT, RECT_BOTTOM_OFFSET)};
		}
	}

	@Override
	public void setShown(long window, boolean shown)
	{
		call(showWindowAsync, window, shown ? SW_SHOW : SW_HIDE);
	}

	@Override
	public void requestClose(long window)
	{
		call(postMessage, window, WM_CLOSE, 0L, 0L);
	}

	@Override
	public boolean mouseButtonPressed()
	{
		// Both buttons are always read, because reading clears the "pressed since last
		// call" flag.
		final int left = (short) call(getAsyncKeyState, VK_LBUTTON);
		final int right = (short) call(getAsyncKeyState, VK_RBUTTON);
		return ((left | right) & KEY_DOWN_OR_PRESSED) != 0;
	}

	@Override
	public long windowUnderCursor()
	{
		try (Arena arena = Arena.ofConfined())
		{
			final MemorySegment point = arena.allocate(POINT);
			call(getCursorPos, point);
			return (long) call(windowFromPoint, point);
		}
	}

	@Override
	public long rootOf(long window)
	{
		return (long) call(getAncestor, window, GA_ROOT);
	}

	@Override
	public long focusedWindow(long window)
	{
		try (Arena arena = Arena.ofConfined())
		{
			final MemorySegment info = arena.allocate(GUI_THREAD_INFO_SIZE, Long.BYTES);
			info.set(JAVA_INT, 0, GUI_THREAD_INFO_SIZE);
			call(getGuiThreadInfo, threadOf(window), info);
			return info.get(JAVA_LONG, GUI_THREAD_INFO_FOCUS_OFFSET);
		}
	}

	@Override
	public void focus(long window)
	{
		// SetFocus only reaches windows of threads that share the caller's input queue.
		final int current = (int) call(getCurrentThreadId);
		final int target = threadOf(window);
		call(attachThreadInput, current, target, 1);
		try
		{
			call(setFocus, window);
		} finally
		{
			call(attachThreadInput, current, target, 0);
		}
	}

	private int threadOf(long window)
	{
		return (int) call(getWindowThreadProcessId, window, MemorySegment.NULL);
	}

	private MethodHandle function(String name, MemoryLayout result, MemoryLayout... arguments)
	{
		return linker.downcallHandle(user32.findOrThrow(name), FunctionDescriptor.of(result, arguments));
	}

	private static Object call(MethodHandle function, Object... arguments)
	{
		try
		{
			return function.invokeWithArguments(arguments);
		} catch (Throwable e)
		{
			throw new IllegalStateException("Native window call failed", e);
		}
	}
}
