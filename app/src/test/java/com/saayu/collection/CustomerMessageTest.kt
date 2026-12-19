package com.saayu.collection

import com.saayu.collection.domain.CustomerMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class CustomerMessageTest {
    private fun render(template: String, code: String = "VK4498", terms: String = "Free shipping") =
        CustomerMessage.render(template, "Georgette Handwork", code, 999, listOf("Teal", "Mustard"), terms)

    @Test fun fillsAllPlaceholders() {
        assertEquals(
            "Georgette Handwork (VK4498) \u20B9999 Teal, Mustard\nFree shipping",
            render("{name} ({code}) {price} {colors}\n{terms}"),
        )
    }

    @Test fun placeholdersAreCaseInsensitive() {
        assertEquals("Georgette Handwork \u20B9999", render("{Name} {PRICE}"))
    }

    @Test fun missingCodeDropsEmptyBrackets() {
        assertEquals("Georgette Handwork is \u20B9999", render("{name} ({code}) is {price}", code = ""))
    }

    @Test fun emptyTermsDoNotLeaveBlankLines() {
        assertEquals("Hi! Georgette Handwork", render("Hi! {name}\n\n\n{terms}", terms = ""))
    }

    @Test fun defaultTemplateRenders() {
        assertEquals(
            "Hi! Georgette Handwork (VK4498) is available for \u20B9999.\n\nFree shipping",
            render(CustomerMessage.DEFAULT_TEMPLATE),
        )
    }

    @Test fun dollarSignsInValuesAreKept() {
        assertEquals("A$1B", CustomerMessage.render("{name}", "A\$1B", "", 1, emptyList(), ""))
    }

    @Test fun statusCaptionHasDetailsButNoPrice() {
        assertEquals(
            "Georgette Handwork\nCode: VK4498\n\nBeautiful handcrafted saree\nBlouse : Digital Print\n\nColors: Teal, Mustard",
            CustomerMessage.statusCaption(
                "Georgette Handwork", "VK4498", listOf("Teal", "Mustard"),
                "Beautiful handcrafted saree\nNew price 799 /-\nPrice: \u20B9949\n\nBlouse : Digital Print\nRs 700",
            ),
        )
        assertEquals("Georgette Handwork", CustomerMessage.statusCaption("Georgette Handwork", "", emptyList()))
    }
}
