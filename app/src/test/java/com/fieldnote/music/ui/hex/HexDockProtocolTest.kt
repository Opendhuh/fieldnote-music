package com.fieldnote.music.ui.hex

import org.junit.Assert.*
import org.junit.Test

class HexDockProtocolTest {
    private val saved = """{"q":[0,0,0,1],"scale":1.5,"shell":"#ff491d","finish":1,"color":0,"soft":true,"rack":{"model":0,"visible":true,"parked":true,"yaw":-14.2,"profiles":[["#ff491d",1,0],["#c4ea46",2,2],["#b8c0cc",0,0]],"banks":[[1,2,3,4,5,0],[1,2,5,0],[1,0]]}}"""

    @Test fun originalAndMultiCasePosesAreBounded() {
        assertTrue(HexProtocol.validPose(saved))
        assertTrue(HexProtocol.validPose(saved.substringBefore(",\"rack\"") + "}"))
        assertTrue(HexProtocol.validPose(saved.replace("\"model\":0", "\"model\":2")
            .replaceFirst("#ff491d", "#b8c0cc").replace("\"finish\":1", "\"finish\":0")
            .replace("[1,0]", "[7,6]")))
        assertTrue(HexProtocol.validPose(saved.replace("true","false")))
        assertFalse(HexProtocol.validPose(saved + " ".repeat(HexProtocol.MAX_POSE_SIZE)))
    }

    @Test fun impossibleOrDuplicateScreensAreRejected() {
        listOf(
            "[1,2,5,0]" to "[1,2,1,0]", "[1,2,5,0]" to "[1,2,6,0]",
            "[1,2,3,4,5,0]" to "[0,1,2,3,4,5]", "[1,0]" to "[0,8]",
            "[1,0]" to "[1,1]", "[1,0]" to "[1]", "\"visible\":true" to "\"visible\":false",
            "\"model\":0" to "\"model\":3", "-14.2" to "181"
        ).forEach { (from, to) -> assertFalse(to, HexProtocol.validPose(saved.replace(from, to))) }
    }

    @Test fun noMediaOrArbitraryCssCanBeSmuggledInAnInactiveProfile() {
        listOf(
            "#c4ea46" to "url(content://private)", "1.5" to "\"1.5\"",
            "2,2]" to "2,3]", "2,2]" to "6,1]", "\"soft\":true" to "\"soft\":\"true\"",
            "\"model\":0" to "\"model\":0,\"uri\":\"private\"", "\"yaw\":-14.2" to "\"yaw\":null"
        ).forEach { (from, to) -> assertFalse(to, HexProtocol.validPose(saved.replace(from, to))) }
        assertFalse(HexProtocol.validPose(saved.replaceFirst("#ff491d","#aa3322")))
    }

    @Test fun localResourcesIncludeAllDockModules() {
        for (name in listOf("station.js", "station.css", "models.js", "models.css"))
            assertTrue(name in HexProtocol.assets)
        assertFalse("foo/../station.js" in HexProtocol.assets)
    }
}
