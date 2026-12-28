"""Authenticated Apache Thrift client for the Minecraft TestKit harness."""

import os

from thrift.protocol import TBinaryProtocol
from thrift.transport import TSocket, TTransport

from testkit_harness import HarnessService


TOKEN_ENVIRONMENT_VARIABLE = "TESTKIT_HARNESS_TOKEN"
DEFAULT_TIMEOUT_MS = 30_000


class HarnessClient:
	"""Owns an authenticated transport and delegates endpoint calls to generated bindings."""

	def __init__(self, host, port, token=None, timeout_ms=DEFAULT_TIMEOUT_MS):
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

		socket = TSocket.TSocket(host, port)
		socket.setTimeout(timeout_ms)
		self._transport = TTransport.TBufferedTransport(socket)
		try:
			self._transport.open()
			protocol = TBinaryProtocol.TBinaryProtocol(self._transport)
			protocol.writeString(token)
			self._transport.flush()
			self._client = HarnessService.Client(protocol)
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

	def __getattr__(self, name):
		return getattr(self._client, name)