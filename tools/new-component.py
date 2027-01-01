#!/usr/bin/env python3
"""Start a Riso component without editing shared registries or replacing existing files."""

import argparse
from pathlib import Path
import re


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("name", help="Public composable name, such as RisoBookmark")
    name = parser.parse_args().name
    if not re.fullmatch(r"Riso[A-Z][A-Za-z0-9]*", name):
        parser.error("Use a name beginning with Riso and a capital letter")

    root = Path(__file__).resolve().parents[1]
    package = "me.haroldmartin.riso"

    def source(source_set, suffix=""):
        return root / "src" / source_set / "kotlin" / package.replace(".", "/") / f"{name}{suffix}.kt"

    files = {
        source("main"): """
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Displays [label]. Replace this description with the component's purpose.
 *
 * @param label The text to show.
 * @param modifier Applied to the component.
 */
@Composable
public fun NAME(label: String, modifier: Modifier = Modifier) {
    Text(text = label, modifier = modifier, style = RisoTheme.typography.label)
}
""",
        source("test", "Test"): """
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NAMETest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun displaysTheLabel() {
        composeRule.setContent { RisoTheme { NAME(label = "Example") } }
        composeRule.onNodeWithText("Example").assertIsDisplayed()
    }
}
""",
        source("screenshotTest", "Preview"): """
import androidx.compose.runtime.Composable
import com.android.tools.screenshot.PreviewTest

@PreviewTest
@RisoPreviews
@Composable
private fun NAMEPreview() = Gallery {
    NAME(label = "Example")
}
""",
    }
    for path in files:
        if path.exists() or path.is_symlink():
            parser.error(f"Already exists: {path}")
    for path in source("main").parent.glob("*.kt"):
        if re.search(rf"\b(?:fun|class|object|interface)\s+(?:<[^>]+>\s+)?{name}\b", path.read_text(encoding="utf-8")):
            parser.error(f"{name} is already declared in {path.name}")
    for path, template in files.items():
        with path.open("x", encoding="utf-8") as target:
            target.write(f"package {package}\n" + template.replace("NAME", name))
        print(path.relative_to(root))
    print("""
Next steps
- Add behavior, accessibility checks, KDoc and translations.
- Register the showcase demo in Demo.kt and cover it in ShowcaseTest.
- Update README.md, GLOSSARY.md and tools/components.md.in.
- Run ./gradlew updateDebugScreenshotTest and review all four images.
- Run ./gradlew generateComponentDocs releaseApiDump and inspect the changes.
- Run the pre-merge checks listed in docs/contributing.md.
""")


if __name__ == "__main__":
    main()
