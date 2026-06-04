package com.fireengineer.shuttlerun

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.fireengineer.shuttlerun.navigation.ShuttleRunNavGraph
import com.fireengineer.shuttlerun.presentation.theme.ShuttleRunTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ShuttleRunTheme {
                ShuttleRunNavGraph()
            }
        }
    }
}
