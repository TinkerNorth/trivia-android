import contextlib
import io
import json
import unittest
from types import SimpleNamespace
from unittest.mock import patch
from urllib.parse import urlsplit

import check_trivia_server as checker


class BudgetTests(unittest.TestCase):
    def test_only_usable_unique_files_take_space_and_a_degraded_pack_can_start(self):
        image = (checker.REPO_ROOT / 'api/sample/v1/media/movie-night/fish.png').read_bytes()
        opaque = (checker.REPO_ROOT / 'api/sample/v1/media/space/sally-ride-original.jpg').read_bytes()
        files = ['invalid.png', 'one.png', 'one.png', 'oversize.png', 'two.png', 'last.png']
        star = {'id': 'star', 'type': 'mystery_star', 'name': 'Star', 'clues': ['Clue'], 'portrait': {'cutout': 'opaque.jpg'}}
        pack = json.dumps({'schemaVersion': 1, 'questions': [star] + [
            {'id': 'q' + str(i), 'type': 'true_false', 'statement': 'True?', 'answer': True, 'image': file}
            for i, file in enumerate(files)
        ]}).encode()
        catalog = json.dumps({'schemaVersion': 1, 'packs': [{'id': 'quiz', 'title': 'Quiz', 'url': 'pack.json'}]}).encode()
        bodies = {'catalog.json': catalog, 'pack.json': pack, 'invalid.png': b'bad', 'one.png': image,
                  'oversize.png': image + b'x', 'two.png': image, 'last.png': image, 'opaque.jpg': opaque}
        budget = len(pack) + len(opaque) + 2 * len(image)

        def fetch(url, _policy, limit, document=None):
            response = checker.Response(url)
            body = bodies[urlsplit(url).path.rsplit('/', 1)[1]]
            response.over_limit = len(body) > limit
            if response.over_limit:
                response.error = 'over limit'
            else:
                response.body, response.size = body, len(body)
            return response

        for strict in (False, True):
            output = io.StringIO()
            args = SimpleNamespace(strict=strict, no_media=False, debug=False, app_version='1.0.0')
            with self.subTest(strict=strict), patch.object(checker, 'fetch', side_effect=fetch):
                with patch.object(checker, 'PACK_MAX_BYTES', budget), contextlib.redirect_stdout(output):
                    self.assertEqual(int(strict), checker.check_server('https://example.org', args))
            self.assertIn('4 pictures could not be downloaded', output.getvalue())
            self.assertIn('1 of 1 pack ready', output.getvalue())
            self.assertIn('3 files', output.getvalue())
            self.assertIn('remaining pack budget', output.getvalue())


if __name__ == '__main__':
    unittest.main()
