package vn.edu.docintel.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import vn.edu.docintel.android.ui.AppShell
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DocumentIntelligenceTheme {
                AppShell()
            }
        }
    }
}
