import os
import sys
import unittest
from pathlib import Path
from unittest.mock import Mock, patch

# Load the source-tree client and its generated Thrift bindings without requiring installation.
SOURCE_ROOT = Path(__file__).resolve().parents[3]
sys.path[:0] = [str(SOURCE_ROOT / 'src' / 'main' / 'python'), str(SOURCE_ROOT / 'src' / 'generated' / 'python')]

import harness_client
from harness_client import HarnessClient


class HarnessClientTest(unittest.TestCase):
    def setUp(self):
        self.socket = Mock()
        self.transport = Mock()
        self.protocol = Mock()
        self.service = Mock()

    def test_authenticates_before_exposing_generated_service_client(self):
        events = []
        self.transport.open.side_effect = lambda: events.append("open")
        self.protocol.writeString.side_effect = lambda token: events.append(("authenticate", token))
        self.transport.flush.side_effect = lambda: events.append("flush")

        def create_service_client(protocol):
            events.append("client")
            return self.service

        service_client = Mock(side_effect=create_service_client)

        with patch.object(harness_client.TSocket, "TSocket", return_value=self.socket) as make_socket:
            with patch.object(harness_client.TTransport, "TBufferedTransport", return_value=self.transport) as buffer_transport:
                with patch.object(harness_client.TBinaryProtocol, "TBinaryProtocol", return_value=self.protocol) as make_protocol:
                    with patch.object(harness_client.HarnessService, "Client", service_client):
                        client = HarnessClient("127.0.0.1", 9090, "launch-token", timeout_ms=2500)

        make_socket.assert_called_once_with("127.0.0.1", 9090)
        self.socket.setTimeout.assert_called_once_with(2500)
        buffer_transport.assert_called_once_with(self.socket)
        make_protocol.assert_called_once_with(self.transport)
        self.assertEqual(["open", ("authenticate", "launch-token"), "flush", "client"], events)
        service_client.assert_called_once_with(self.protocol)

        self.service.isReady.return_value = True
        self.assertTrue(client.isReady())
        self.service.isReady.assert_called_once_with()
        client.close()
        self.transport.close.assert_called_once_with()

    def test_reads_launch_token_from_environment(self):
        with patch.dict(os.environ, {"TESTKIT_HARNESS_TOKEN": "environment-token"}):
            with patch.object(harness_client.TSocket, "TSocket", return_value=self.socket):
                with patch.object(harness_client.TTransport, "TBufferedTransport", return_value=self.transport):
                    with patch.object(harness_client.TBinaryProtocol, "TBinaryProtocol", return_value=self.protocol):
                        with patch.object(harness_client.HarnessService, "Client", return_value=self.service):
                            HarnessClient("127.0.0.1", 9090)

        self.protocol.writeString.assert_called_once_with("environment-token")

    def test_rejects_missing_launch_token_without_connecting(self):
        with patch.dict(os.environ, {}, clear=True):
            with self.assertRaisesRegex(ValueError, "TESTKIT_HARNESS_TOKEN"):
                HarnessClient("127.0.0.1", 9090)

        self.socket.open.assert_not_called()

    def test_context_manager_closes_transport(self):
        with patch.object(harness_client.TSocket, "TSocket", return_value=self.socket):
            with patch.object(harness_client.TTransport, "TBufferedTransport", return_value=self.transport):
                with patch.object(harness_client.TBinaryProtocol, "TBinaryProtocol", return_value=self.protocol):
                    with patch.object(harness_client.HarnessService, "Client", return_value=self.service):
                        with HarnessClient("127.0.0.1", 9090, "launch-token"):
                            pass

        self.transport.close.assert_called_once_with()

    def test_closes_transport_when_authentication_fails(self):
        self.protocol.writeString.side_effect = RuntimeError("write failed")
        with patch.object(harness_client.TSocket, "TSocket", return_value=self.socket):
            with patch.object(harness_client.TTransport, "TBufferedTransport", return_value=self.transport):
                with patch.object(harness_client.TBinaryProtocol, "TBinaryProtocol", return_value=self.protocol):
                    with patch.object(harness_client.HarnessService, "Client", return_value=self.service):
                        with self.assertRaisesRegex(RuntimeError, "write failed"):
                            HarnessClient("127.0.0.1", 9090, "launch-token")

        self.transport.close.assert_called_once_with()


if __name__ == "__main__":
    unittest.main()