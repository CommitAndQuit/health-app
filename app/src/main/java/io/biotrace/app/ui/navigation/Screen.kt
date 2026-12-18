package io.biotrace.app.ui.navigation

sealed class Screen(val route: String) {
    data object Main : Screen("vitals")
    data object Permissions : Screen("permissions")
    data object Settings : Screen("settings")
    data object VitalDetail : Screen("vitals_detail/{metricType}") {
        fun createRoute(metricType: String): String = "vitals_detail/$metricType"
    }
}
