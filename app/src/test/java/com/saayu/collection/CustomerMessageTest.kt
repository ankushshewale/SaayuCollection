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
            "Hi! Georgette Handwork (VK4498) is available for \u20B9999.\n\nPure georgette",
            CustomerMessage.render(CustomerMessage.DEFAULT_TEMPLATE, "Georgette Handwork", "VK4498", 999, emptyList(), "", "Pure georgette"),
        )
    }

    @Test fun termsFollowTheMessageOnlyWhenThereAreTerms() {
        assertEquals("Hello\n\nFree shipping", CustomerMessage.withTerms("Hello", " Free shipping "))
        assertEquals("Hello", CustomerMessage.withTerms("Hello", ""))
    }

    @Test fun savedWordsAreNeverSwapped() {
        // The old default is cleared once by the upgrade to database 18, not substituted while reading.
        assertEquals(CustomerMessage.OLD_DEFAULT_TEMPLATE, CustomerMessage.normalize(CustomerMessage.OLD_DEFAULT_TEMPLATE))
        assertEquals(CustomerMessage.DEFAULT_TEMPLATE, CustomerMessage.normalize(null))
        assertEquals("My own {name}", CustomerMessage.normalize("My own {name}"))
    }

    @Test fun termsShowOnceWhereTyped() {
        fun render(template: String, terms: String) = CustomerMessage.render(template, "Silk", "S1", 600, emptyList(), terms)
        assertEquals("Silk\nNo returns.\nBye", render("{name}\n{terms}\nBye{terms}", "No returns."))
        assertEquals("Silk\nBye", render("{name}\n{TERMS}\nBye", ""))
        assertEquals("Silk", render("{name}", "No returns."))
    }

    @Test fun detailsLeaveOutPriceLines() {
        assertEquals("Soft georgette\nHandwork", CustomerMessage.detailsOf("Soft georgette\nPrice 640/-\n\nHandwork"))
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
