package com.wifimapper

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.wifimapper.navigation.WiFiMapperNavHost
import com.wifimapper.ui.theme.WiFiMapperTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WiFiMapperTheme {
                WiFiMapperNavHost()
            }
        }
    }
}
