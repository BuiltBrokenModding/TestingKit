"""Append-only JSON Lines log of the calls a Python test makes to the harness."""

import json
import sys
import threading
import time
from pathlib import Path


ACTION_LOG_ENVIRONMENT_VARIABLE = "TESTKIT_HARNESS_ACTION_LOG"
MAX_SUMMARY_LENGTH = 200


def summarize_value(value):
	"""Returns a short text form of a value; binary data is reduced to its length."""
	if isinstance(value, (bytes, bytearray, memoryview)):
		return "<{} bytes>".format(len(value))
	text = value if isinstance(value, str) else repr(value) if not isinstance(value, (bool, int, float)) else str(value)
	if len(text) > MAX_SUMMARY_LENGTH:
		return text[:MAX_SUMMARY_LENGTH - 3] + "..."
	return text


def _describe_step(step):
	"""A `SequenceStep` as `name(field=value)`; its repr would list every field that is not set."""
	for name, arguments in vars(step).items():
		if arguments is not None:
			return "{}({})".format(name, ", ".join("{}={!r}".format(field, value)
					for field, value in vars(arguments).items() if value is not None))
	return repr(step)


def _argument_value(value):
	if value is None or isinstance(value, (bool, int, float)):
		return value
	if isinstance(value, list) and value and all(type(item).__name__ == "SequenceStep" for item in value):
		return summarize_value(", ".join(_describe_step(step) for step in value))
	return summarize_value(value)


def _record_outcome(record, result):
	"""An `OperationResult` is logged by its state, and as an error when the operation failed."""
	if type(result).__name__ != "OperationResult":
		record["result"] = summarize_value(result)
		return
	# Taken from the bindings that made the result, so that the log itself does not need Thrift
	states = sys.modules[type(result).__module__].OperationState
	if result.state == states.FAILED:
		record["error"] = summarize_value("{}: {}".format(result.error.key, result.error.message))
		return
	outcome = [states._VALUES_TO_NAMES[result.state]]
	if result.payload is not None:
		if getattr(result.payload, "sequence", None) is not None:
			outcome.append("{} steps".format(len(result.payload.sequence.steps)))
		else:
			outcome += [repr(value) for value in vars(result.payload).values() if value is not None]
	record["result"] = summarize_value(" ".join(outcome))


class ActionLog:
	"""Records each call with its start time (epoch seconds), duration, arguments, and outcome.

	The launch token is never an argument of an endpoint call, so it cannot reach this log.
	"""

	def __init__(self, path, clock=time.time):
		self.path = Path(path)
		self.path.parent.mkdir(parents=True, exist_ok=True)
		self._clock = clock
		self._lock = threading.Lock()

	def call(self, method, function, args, kwargs):
		"""Runs function(*args, **kwargs), logs the call, and returns or re-raises its outcome."""
		record = {"type": "thrift", "method": method, "t": self._clock()}
		record["args"] = [_argument_value(argument) for argument in args]
		if kwargs:
			record["kwargs"] = {key: _argument_value(value) for key, value in kwargs.items()}
		try:
			result = function(*args, **kwargs)
		except BaseException as error:
			record["error"] = "{}: {}".format(type(error).__name__, summarize_value(str(error)))
			raise
		else:
			if result is not None:
				_record_outcome(record, result)
			return result
		finally:
			record["duration_ms"] = round((self._clock() - record["t"]) * 1000, 3)
			self._write(record)

	def wrap(self, method, function):
		"""Returns function with every call logged under the given method name."""
		def logged(*args, **kwargs):
			return self.call(method, function, args, kwargs)
		return logged

	def annotate(self, record_type, **fields):
		"""Writes a record that is not a harness call, such as the start of a script section."""
		record = {"type": record_type}
		record.update(fields)
		record["t"] = self._clock()
		self._write(record)

	def _write(self, record):
		line = json.dumps(record, separators=(",", ":")) + "\n"
		with self._lock:
			with self.path.open("a", encoding="utf-8") as output:
				output.write(line)
