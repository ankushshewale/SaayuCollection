package com.saayu.collection

import com.saayu.collection.domain.Pricing
import com.saayu.collection.domain.WhatsAppParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppParserTest {
    private val mauliMessage = """
Product code : VK4498

Soft pure Georgette handwork sarees 

It has all over Digital print with  *handwork (Khatli) work  Digital printed saree. 

   Beautiful handcrafted saree
With fency arri work

    Blouse : Digital Print
       Handwork Unstich

     

         New price 799 /-fix free shipping

           Ready stocks

   Qualityproducts
      Handwork sarees
          Heavy Soft Georgette

       🦁 BE ORIGINAL🦁
    """.trimIndent()

    @Test
    fun readsCodePriceNameShippingAndStock() {
        val result = WhatsAppParser.parse(mauliMessage)
        assertEquals("VK4498", result.code)
        assertEquals(799, result.price)
        assertEquals("Soft pure Georgette handwork sarees", result.name)
        assertEquals(true, result.freeShipping)
        assertEquals(true, result.inStock)
    }

    @Test
    fun keepsOtherDescriptionLinesAsNotes() {
        val result = WhatsAppParser.parse(mauliMessage)
        assertTrue(result.notes.contains("Beautiful handcrafted saree"))
        assertTrue(result.notes.contains("Blouse : Digital Print"))
        assertTrue(!result.notes.contains("799"))
        assertTrue(!result.notes.contains("VK4498"))
    }

    @Test
    fun unknownFieldsStayEmpty() {
        val result = WhatsAppParser.parse("Lovely cotton saree")
        assertNull(result.code)
        assertNull(result.price)
        assertNull(result.freeShipping)
        assertNull(result.inStock)
        assertEquals("Lovely cotton saree", result.name)
    }

    @Test
    fun readsSoldOut() {
        val result = WhatsAppParser.parse("Product code : AB12\nPrice: Rs. 1250\nSold out")
        assertEquals("AB12", result.code)
        assertEquals(1250, result.price)
        assertEquals(false, result.inStock)
    }

    @Test
    fun sellingPriceIsWholesalePlusMargin() {
        assertEquals(999, Pricing.sellingPrice(799, 200))
    }
}
