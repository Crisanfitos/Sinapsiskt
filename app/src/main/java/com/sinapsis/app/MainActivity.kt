package com.sinapsis.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.sinapsis.app.ui.navigation.AppNavigation
import com.sinapsis.app.ui.theme.SinapsisColors
import com.sinapsis.app.ui.theme.SinapsisTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SinapsisTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = SinapsisColors.Background
                ) {
                    AppNavigation()
                }
            }
        }
    }
}
