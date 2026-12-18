package dev.island.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AccessoryStyleTest {
    @Test fun `Air6 Pro matches spacing variants and survives renaming`() {
        val expected = AccessoryStyle(AccessoryShape.REALME_AIR, AccessoryFinish.TITANIUM)
        for (model in listOf("realme Buds Air6 Pro", "REALME Buds Air 6 Pro", "realmeBudsAir6Pro", "Buds Air6-Pro")) {
            assertEquals(model, expected, AccessoryStyle.resolve(model, "My AirPods"))
        }
    }

    @Test fun `Air6 Pro uses chosen finish unless a colour is explicitly named`() {
        val model = "realme Buds Air6 Pro"
        val blue = AccessoryFinish.SILVER_BLUE
        assertEquals(blue, AccessoryStyle.resolve(model, "Commute", realmeFinish = blue).finish)
        assertEquals(blue, AccessoryStyle.resolve(null, "$model (Silver Blue)").finish)
        assertEquals(blue, AccessoryStyle.resolve(model, "Silver-Blue").finish)
        assertEquals(AccessoryFinish.TITANIUM, AccessoryStyle.resolve("$model Titanium Twilight", "Blue", realmeFinish = blue).finish)
    }

    @Test fun `known earbuds have distinct silhouettes and respect colour words`() {
        assertEquals(AccessoryStyle(AccessoryShape.NOTHING_EAR, AccessoryFinish.YELLOW), AccessoryStyle.resolve("Nothing Ear (a) Yellow", null))
        assertEquals(AccessoryStyle(AccessoryShape.STEM, AccessoryFinish.WHITE), AccessoryStyle.resolve(null, "Black’s AirPods Pro 2"))
        assertEquals(AccessoryStyle(AccessoryShape.EARBUDS, AccessoryFinish.BLACK), AccessoryStyle.resolve("Galaxy Buds2 Pro", "Black"))
        assertEquals(AccessoryShape.STEM, AccessoryStyle.resolve("Galaxy Buds3 Pro", null).shape)
    }

    @Test fun `headphones and speakers are not classified as in ear buds`() {
        assertEquals(AccessoryShape.HEADPHONES, AccessoryStyle.resolve("AirPods Max", null).shape)
        assertEquals(AccessoryShape.HEADPHONES, AccessoryStyle.resolve("WH-1000XM5", null).shape)
        assertEquals(AccessoryShape.SPEAKER, AccessoryStyle.resolve("JBL Flip 6", null).shape)
        assertEquals(AccessoryShape.SPEAKER, AccessoryStyle.resolve(null, null, AccessoryShape.SPEAKER).shape)
    }

    @Test fun `generic names and partial words do not imply a specific product or finish`() {
        val generic = AccessoryStyle(AccessoryShape.EARBUDS, AccessoryFinish.GRAY)
        for (name in listOf(null, "Earbuds", "Fred's Bluetooth", "Blueberry", "Air Traffic", "Nothing Earphones", "realme")) {
            assertEquals(name, generic, AccessoryStyle.resolve(name, null, realmeFinish = AccessoryFinish.SILVER_BLUE))
        }
        assertEquals(AccessoryShape.STEM, AccessoryStyle.resolve("realme Buds Air6", null).shape)
    }
}
