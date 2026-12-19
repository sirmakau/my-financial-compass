package com.financialcompass.sms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MpesaSmsTest {

    @Test
    public void onlyTheMpesaSenderIsAccepted() {
        assertTrue(MpesaSms.isMpesaSender("MPESA"));
        assertTrue(MpesaSms.isMpesaSender(" mpesa "));
        assertTrue(MpesaSms.isMpesaSender("M-PESA"));
    }

    @Test
    public void otherSendersAreRejected() {
        assertFalse(MpesaSms.isMpesaSender("AirtelAlert"));
        assertFalse(MpesaSms.isMpesaSender("SAFARICOM"));
        assertFalse(MpesaSms.isMpesaSender("MPESA_FRAUD"));
        assertFalse(MpesaSms.isMpesaSender("0712345678"));
        assertFalse(MpesaSms.isMpesaSender(null));
    }

    @Test
    public void readsTheCodeFromTheLeadingToken() {
        assertEquals(
                "SKQ1ABC2DE",
                MpesaSms.transactionCode(
                        "SKQ1ABC2DE Confirmed. Ksh1,000.00 sent to NAIVAS 0712345678 on 1/12/26 at 9:15 AM."));
    }

    @Test
    public void readsALabelledCode() {
        assertEquals(
                "TJK7R2M9QX",
                MpesaSms.transactionCode(
                        "You have received Ksh500.00 from JANE DOE. Transaction code: TJK7R2M9QX."));
    }

    @Test
    public void uppercasesTheCode() {
        assertEquals("SKQ1ABC2DE", MpesaSms.transactionCode("skq1abc2de Confirmed. Ksh20.00 paid to MATATU."));
    }

    @Test
    public void neverMistakesAmountsOrPhonesForACode() {
        assertNull(MpesaSms.transactionCode("You have received Ksh1,000.00 from JANE 0712345678 on 1/12/26"));
        assertNull(MpesaSms.transactionCode("0712345678 Ksh250.00"));
        assertNull(MpesaSms.transactionCode(""));
        assertNull(MpesaSms.transactionCode(null));
    }

    @Test
    public void rejectsTokensOfTheWrongLength() {
        assertNull(MpesaSms.transactionCode("SKQ1ABC2DEZ Confirmed. Ksh20.00 paid to MATATU."));
    }

    @Test
    public void workNameIsStablePerTransactionCode() {
        String first = MpesaSms.workName("SKQ1ABC2DE", "SKQ1ABC2DE Confirmed. Ksh10.00 sent.");
        String second = MpesaSms.workName("SKQ1ABC2DE", "SKQ1ABC2DE Confirmed. Ksh99.00 sent.");
        assertEquals(first, second);
        assertNotEquals(first, MpesaSms.workName("TJK7R2M9QX", "TJK7R2M9QX Confirmed. Ksh10.00 sent."));
    }

    @Test
    public void workNameFallsBackToTheTextWhenNoCodeIsFound() {
        String a = MpesaSms.workName(null, "Ksh50.00 paid");
        assertEquals(a, MpesaSms.workName(null, "Ksh50.00 paid"));
        assertNotEquals(a, MpesaSms.workName(null, "Ksh60.00 paid"));
        assertTrue(a.startsWith("mpesa-sms-"));
    }
}
