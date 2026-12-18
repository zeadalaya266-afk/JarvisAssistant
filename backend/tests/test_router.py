import unittest

from app.router import choose_provider


class ProviderRoutingTests(unittest.TestCase):
    def test_simple_prompt_uses_local(self):
        self.assertEqual(choose_provider("مرحبا", "auto", True), "local")

    def test_coding_prompt_uses_gemini_when_configured(self):
        self.assertEqual(choose_provider("ساعدني في Python", "auto", True), "gemini")

    def test_coding_prompt_falls_back_to_local_without_gemini(self):
        self.assertEqual(choose_provider("ساعدني في Python", "auto", False), "local")

    def test_explicit_local_mode_wins(self):
        self.assertEqual(choose_provider("اكتب كود Python", "local", True), "local")

    def test_forced_gemini_requires_key(self):
        with self.assertRaises(ValueError):
            choose_provider("مرحبا", "gemini", False)


if __name__ == "__main__":
    unittest.main()
