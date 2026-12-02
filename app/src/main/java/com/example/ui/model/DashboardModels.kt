package com.example.ui.model

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.example.R
import com.example.ui.theme.CollectionsEmerald
import com.example.ui.theme.CollectionsEmeraldBg
import com.example.ui.theme.DealerRose
import com.example.ui.theme.DealerRoseBg
import com.example.ui.theme.LocationOrange
import com.example.ui.theme.LocationOrangeBg
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.LogoutRedBg
import com.example.ui.theme.OrdersPurple
import com.example.ui.theme.OrdersPurpleBg
import com.example.ui.theme.OutstandingTeal
import com.example.ui.theme.OutstandingTealBg
import com.example.ui.theme.PriceListSky
import com.example.ui.theme.PriceListSkyBg
import com.example.ui.theme.ReportsIndigo
import com.example.ui.theme.ReportsIndigoBg
import com.example.ui.theme.SchemesMagenta
import com.example.ui.theme.SchemesMagentaBg
import com.example.ui.theme.SettingsSlate
import com.example.ui.theme.SettingsSlateBg
import com.example.ui.theme.TargetBlue
import com.example.ui.theme.TargetBlueBg
import com.example.ui.theme.TravelingAmber
import com.example.ui.theme.TravelingAmberBg
import com.example.ui.theme.UserFormGreen
import com.example.ui.theme.UserFormGreenBg

enum class DashboardModule(
    val id: String,
    @param:StringRes val titleRes: Int,
    val iconColor: Color,
    val badgeBgColor: Color
) {
    TARGET_SHEET(
        id = "target_sheet",
        titleRes = R.string.module_target_sheet,
        iconColor = TargetBlue,
        badgeBgColor = TargetBlueBg
    ),
    USER_FORM(
        id = "user_form",
        titleRes = R.string.module_user_form,
        iconColor = UserFormGreen,
        badgeBgColor = UserFormGreenBg
    ),
    ORDERS(
        id = "orders",
        titleRes = R.string.module_orders,
        iconColor = OrdersPurple,
        badgeBgColor = OrdersPurpleBg
    ),
    COLLECTIONS(
        id = "collections",
        titleRes = R.string.module_collections,
        iconColor = CollectionsEmerald,
        badgeBgColor = CollectionsEmeraldBg
    ),
    OUTSTANDING(
        id = "outstanding",
        titleRes = R.string.module_outstanding,
        iconColor = OutstandingTeal,
        badgeBgColor = OutstandingTealBg
    ),
    PRICE_LIST(
        id = "price_list",
        titleRes = R.string.module_price_list,
        iconColor = PriceListSky,
        badgeBgColor = PriceListSkyBg
    ),
    DEALER_MANAGEMENT(
        id = "dealer_management",
        titleRes = R.string.module_dealer_management,
        iconColor = DealerRose,
        badgeBgColor = DealerRoseBg
    ),
    LOCATION_MAPPING(
        id = "location_mapping",
        titleRes = R.string.module_location_mapping,
        iconColor = LocationOrange,
        badgeBgColor = LocationOrangeBg
    ),
    TRAVELING(
        id = "traveling",
        titleRes = R.string.module_traveling,
        iconColor = TravelingAmber,
        badgeBgColor = TravelingAmberBg
    ),
    SCHEMES(
        id = "schemes",
        titleRes = R.string.module_schemes,
        iconColor = SchemesMagenta,
        badgeBgColor = SchemesMagentaBg
    ),
    REPORTS(
        id = "reports",
        titleRes = R.string.module_reports,
        iconColor = ReportsIndigo,
        badgeBgColor = ReportsIndigoBg
    ),
    SETTINGS(
        id = "settings",
        titleRes = R.string.module_settings,
        iconColor = SettingsSlate,
        badgeBgColor = SettingsSlateBg
    );

    companion object {
        fun fromId(id: String): DashboardModule? = entries.firstOrNull { it.id == id }
    }
}

enum class BottomNavTab(
    val id: String,
    @param:StringRes val contentDescriptionRes: Int,
    @param:StringRes val shortLabelRes: Int,
    val linkedModule: DashboardModule?
) {
    DASHBOARD("dashboard", R.string.nav_dashboard, R.string.nav_dashboard, null),
    TARGET_SHEET("target_sheet", R.string.module_target_sheet, R.string.nav_target, DashboardModule.TARGET_SHEET),
    ORDERS("orders", R.string.module_orders, R.string.nav_orders, DashboardModule.ORDERS),
    COLLECTIONS("collections", R.string.module_collections, R.string.nav_collections, DashboardModule.COLLECTIONS),
    DEALER_MANAGEMENT("dealer_management", R.string.module_dealer_management, R.string.nav_dealers, DashboardModule.DEALER_MANAGEMENT),
    TRAVELING("traveling", R.string.module_traveling, R.string.nav_travel, DashboardModule.TRAVELING)
}
