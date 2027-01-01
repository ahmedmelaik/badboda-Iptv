package com.badboda.iptv.ui

import com.badboda.iptv.ui.screens.Tab

/**
 * Debug builds only: lets the screenshot workflow open the app straight on a tab or page
 * with made-up demo content (adb: am start ... --ez demo true --es tab LIVE --es screen movie).
 */
object DemoLaunch {
    var active = false
    var tab: Tab? = null
    var screen: String? = null
    /** Screenshot tests: open the programme guide once the playlist is in. */
    var guide = false

    /** Screenshot tests on the TV emulator: lay out as a phone would ("--ez phone true"). */
    var phone = false
}
