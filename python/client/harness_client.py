"""Authenticated Apache Thrift client for the Minecraft TestKit harness."""

import os
import time
import uuid
from contextlib import contextmanager

from thrift.protocol import TBinaryProtocol
from thrift.transport import TSocket, TTransport

if __package__:
	from .harness_action_log import ACTION_LOG_ENVIRONMENT_VARIABLE, ActionLog
	from .testkit_harness import HarnessService
else:
	from harness_action_log import ACTION_LOG_ENVIRONMENT_VARIABLE, ActionLog
	from testkit_harness import HarnessService


TOKEN_ENVIRONMENT_VARIABLE = "TESTKIT_HARNESS_TOKEN"
DEFAULT_TIMEOUT_MS = 30_000


def _print(message):
	print("[{}] {}".format(time.strftime("%H:%M:%S"), message), flush=True)


def _box(bounds):
	"""Returns [x1, y1, x2, y2] for screen bounds or a 4-item sequence."""
	if hasattr(bounds, "startX"):
		return [bounds.startX, bounds.startY, bounds.endX, bounds.endY]
	x1, y1, x2, y2 = bounds
	return [x1, y1, x2, y2]


class HarnessClient:
	"""Owns an authenticated transport and delegates endpoint calls to generated bindings."""

	def __init__(self, host, port, token=None, timeout_ms=DEFAULT_TIMEOUT_MS, action_log=None):
		self._action_log = None
		if not isinstance(host, str) or not host.strip():
			raise ValueError("Harness host must not be empty")
		if type(port) is not int or port < 1 or port > 65535:
			raise ValueError("Harness port must be between 1 and 65535")
		if type(timeout_ms) is not int or timeout_ms <= 0:
			raise ValueError("Harness timeout must be a positive number of milliseconds")

		if token is None:
			token = os.environ.get(TOKEN_ENVIRONMENT_VARIABLE)
		if not isinstance(token, str) or not token.strip():
			raise ValueError("{} is not set or is empty".format(TOKEN_ENVIRONMENT_VARIABLE))

		if action_log is None:
			action_log_path = os.environ.get(ACTION_LOG_ENVIRONMENT_VARIABLE)
			if action_log_path:
				action_log = ActionLog(action_log_path)

		socket = TSocket.TSocket(host, port)
		socket.setTimeout(timeout_ms)
		self._transport = TTransport.TBufferedTransport(socket)
		try:
			self._transport.open()
			protocol = TBinaryProtocol.TBinaryProtocol(self._transport)
			protocol.writeString(token)
			self._transport.flush()
			self._client = HarnessService.Client(protocol)
			self._action_log = action_log
		except BaseException:
			self._transport.close()
			raise

	def close(self):
		"""Closes the socket and its buffered transport."""
		self._transport.close()

	def __enter__(self):
		return self

	def __exit__(self, exception_type, exception, traceback):
		self.close()

	@contextmanager
	def section(self, title):
		"""Names the part of a script run inside the block, in the console, the action log and the replay video."""
		identifier = uuid.uuid4().hex[:8]
		_print("Start: {}".format(title))
		if self._action_log is not None:
			self._action_log.annotate("section", phase="start", id=identifier, title=str(title))
		failed = True
		try:
			yield
			failed = False
		finally:
			_print("End: {}{}".format(title, " (failed)" if failed else ""))
			if self._action_log is not None:
				self._action_log.annotate("section", phase="end", id=identifier, title=str(title), failed=failed)

	@contextmanager
	def highlight_slots(self, indexes, label=None):
		"""Boxes container slots in the replay video while the block runs; slots are measured when it starts."""
		boxes = []
		if self._action_log is not None:
			try:
				# Looked up on the generated client, so that the annotation is not listed as a call of the script
				slots = {slot.index: slot for slot in self._client.getContainerSlots().slots}
				for index in indexes:
					slot = slots.get(index)
					if slot is None or slot.bounds is None:
						_print("WARNING cannot highlight slot {}: it is not on the screen".format(index))
					else:
						boxes.append(_box(slot.bounds))
			except Exception as error:
				_print("WARNING cannot highlight slots: {}: {}".format(type(error).__name__, error))
		with self._highlight(boxes, label):
			yield

	@contextmanager
	def highlight_area(self, bounds, label=None):
		"""Boxes a rectangle in the replay video while the block runs.

		`bounds` is a `ScreenBounds` or `(x1, y1, x2, y2)`, in GUI-scaled pixels.
		"""
		boxes = []
		try:
			boxes.append(_box(bounds))
		except (TypeError, ValueError) as error:
			_print("WARNING cannot highlight {!r}: {}".format(bounds, error))
		with self._highlight(boxes, label):
			yield

	@contextmanager
	def _highlight(self, boxes, label):
		if self._action_log is None or not boxes:
			yield
			return
		identifier = uuid.uuid4().hex[:8]
		self._action_log.annotate("highlight", phase="start", id=identifier,
				label=None if label is None else str(label), boxes=boxes)
		try:
			yield
		finally:
			self._action_log.annotate("highlight", phase="end", id=identifier)

	def __getattr__(self, name):
		attribute = getattr(self._client, name)
		if self._action_log is not None and callable(attribute) and not name.startswith("_"):
			return self._action_log.wrap(name, attribute)
		return attribute