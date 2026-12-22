package me.haroldmartin.riso.showcase

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.RisoThemeDefaults

/** Launches the interactive Riso component showcase following Android's light or dark theme. */
class ShowcaseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RisoTheme(colors = RisoThemeDefaults.systemThemeColors()) {
                Showcase()
            }
        }
    }
}
