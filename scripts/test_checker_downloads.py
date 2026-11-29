import io
import unittest
import urllib.error
from unittest.mock import patch

import check_trivia_server as checker


class Reply(io.BytesIO):
    def __init__(self, status, body, length=None):
        super().__init__(body)
        self.status = status
        self.headers = {} if length is None else {"Content-Length": str(length)}


class DownloadTests(unittest.TestCase):
    address = "https://example.org/v1/catalog.json"

    def test_unconditional_document_and_media_require_200(self):
        for status, document in ((201, "catalog"), (204, "pack"), (206, None)):
            with self.subTest(status=status), patch.object(checker._OPENER, "open", return_value=Reply(status, b"ok")) as request:
                result = checker.fetch(self.address, checker.RELEASE, 64, document=document)
                self.assertFalse(result.ok)
                self.assertEqual(status, result.status)
                request.assert_called_once()

    def test_transient_documents_retry_once_but_media_do_not(self):
        for document in ("catalog", "pack", None):
            error = urllib.error.HTTPError(self.address, 503, "unavailable", {}, io.BytesIO())
            with self.subTest(document=document), patch.object(checker.time, "sleep") as delay:
                with patch.object(checker._OPENER, "open", side_effect=[error, Reply(200, b"ok", 2)]) as request:
                    result = checker.fetch(self.address, checker.RELEASE, 64, document=document)
                self.assertEqual(bool(document), result.ok)
                self.assertEqual(2 if document else 1, request.call_count)
                if document:
                    delay.assert_called_once_with(2)
                    self.assertEqual(b"ok", result.body)
                else:
                    delay.assert_not_called()

    def test_media_checks_every_byte_and_only_keeps_the_header(self):
        body = b"x" * (checker.PROBE_BYTES + 17)
        for size, cap, ok in ((len(body), len(body), True), (len(body) + 1, len(body) + 1, False), (None, len(body) - 1, False)):
            with self.subTest(size=size, cap=cap), patch.object(checker._OPENER, "open", return_value=Reply(200, body, size)) as request:
                result = checker.fetch(self.address, checker.RELEASE, cap)
                self.assertEqual(ok, result.ok)
                self.assertFalse(request.call_args.args[0].has_header("Range"))
                if ok:
                    self.assertEqual(len(body), result.size)
                    self.assertEqual(checker.PROBE_BYTES, len(result.body))


class ImageDimensionTests(unittest.TestCase):
    def test_both_image_dimensions_must_be_positive_and_within_pixel_limits(self):
        header = bytearray(26)
        header[:8] = bytes.fromhex("89504e470d0a1a0a")
        for width, height, valid in ((0, 1, False), (1, 0, False), (1, 1, True), (4097, 1, False)):
            with self.subTest(width=width, height=height):
                header[16:20] = width.to_bytes(4, "big")
                header[20:24] = height.to_bytes(4, "big")
                self.assertEqual(valid, checker._judge("image", header)[1])


if __name__ == "__main__":
    unittest.main()
