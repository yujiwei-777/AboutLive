import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch

from fastapi import Response
from bridge import Prompt, Room, Student, electricity, generate, timetable


class BridgeTest(unittest.TestCase):
    def test_timetable(self):
        mod = SimpleNamespace(DATA_DIR='original')

        def capture(*args):
            path = Path(mod.DATA_DIR) / 'test.png'
            path.write_bytes(b'png')
            return {'screenshot_info': {'path': path}}

        mod.get_timetable_screenshot_optimized = capture
        with patch('bridge.plugin', return_value=mod):
            response = Response()
            result = timetable(Student(username='test', password='dummy'), response)
            self.assertEqual(result['image'], 'data:image/png;base64,cG5n')
            self.assertEqual(response.headers['cache-control'], 'no-store')
            self.assertEqual(mod.DATA_DIR, 'original')

    def test_electricity(self):
        mod = SimpleNamespace(BUILDING_MAP={'A':'main'}, AIR_CONDITIONING_MAP={'main':'air'},
                              query_electricity=lambda key, room: '剩余电量：' + key)
        with patch('bridge.plugin', return_value=mod):
            self.assertEqual(electricity(Room(building='A',room='101')), {'main':'main','ac':'air'})

    @patch('bridge.requests.post')
    def test_ollama(self, post):
        post.return_value.json.return_value = {'message':{'content':'sample'}}
        self.assertEqual(generate(Prompt(prompt='write')), {'content':'sample'})
