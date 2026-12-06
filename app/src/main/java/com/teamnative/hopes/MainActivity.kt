package com.teamnative.hopes

import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import com.example.hopes.navigation.HopesNavHost
import com.example.hopes.ui.theme.HopesTheme
import dagger.hilt.android.AndroidEntryPoint

/** 가장 짧은 화면 폭이 이 값(dp) 미만인 기기를 휴대폰으로 보고 세로를 고정한다. Android 16 대형 화면 기준(sw600dp)과 맞춘다. */
private const val PHONE_MAX_SMALLEST_WIDTH_DP = 600

/** Compose Route에서 Hilt ViewModel을 생성할 수 있도록 등록한 Activity 진입점이다. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // 시스템바에 별도 색을 입히지 않고 화면 콘텐츠가 뒤까지 그려지도록 edge-to-edge를 활성화한다.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // 휴대폰(가장 짧은 폭 600dp 미만)은 세로로 고정하고, 태블릿·폴더블은 회전을 허용한다.
        // 폴더블 펼침 등으로 큰 화면에서 재생성되면 이전 고정을 풀어야 하므로 else 분기를 둔다.
        requestedOrientation =
            if (resources.configuration.smallestScreenWidthDp < PHONE_MAX_SMALLEST_WIDTH_DP) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }

        setContent {
            var isDarkThemeEnabled by rememberSaveable {
                // Figma 기준 기본 상태는 라이트 테마다.
                mutableStateOf(false)
            }

            SideEffect {
                WindowCompat
                    .getInsetsController(
                        window,
                        window.decorView,
                    ).apply {
                        isAppearanceLightStatusBars = !isDarkThemeEnabled
                        isAppearanceLightNavigationBars = !isDarkThemeEnabled
                    }
            }

            HopesTheme(darkTheme = isDarkThemeEnabled) {
                // 로컬 화면 전환만 제공하는 UI 데모의 진입점이다.
                HopesNavHost(
                    isDarkThemeEnabled = isDarkThemeEnabled,
                    onDarkThemeChange = { isDarkThemeEnabled = it },
                )
            }
        }
    }
}
