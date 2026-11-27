package com.kattappa.assistant.domain.command

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class QuantitiesTest {
    // ---- phone numbers
    @Test fun phoneDigits_groupedLatin() = assertThat(phoneDigits("call 98765 43210")).isEqualTo("9876543210")
    @Test fun phoneDigits_devanagariDigits() = assertThat(phoneDigits("call ९८७६५ ४३२१०")).isEqualTo("9876543210")
    @Test fun phoneDigits_gujaratiDigits() = assertThat(phoneDigits("૯૮૭૬૫૪૩૨૧૦ પર ફોન કરો")).isEqualTo("9876543210")
    @Test fun phoneDigits_keepsLeadingPlus() = assertThat(phoneDigits("call +91 98765 43210")).isEqualTo("+919876543210")
    @Test fun phoneDigits_tooShort_isNull() = assertThat(phoneDigits("set a timer for 10 minutes")).isNull()
    @Test fun phoneDigits_tooLong_isNull() = assertThat(phoneDigits("1234567890123456")).isNull()
    @Test fun phoneDigits_none_isNull() = assertThat(phoneDigits("call papa")).isNull()

    @Test fun e164_tenDigits() = assertThat(e164India("9876543210")).isEqualTo("+919876543210")
    @Test fun e164_leadingZero() = assertThat(e164India("09876543210")).isEqualTo("+919876543210")
    @Test fun e164_countryCodeNoPlus() = assertThat(e164India("919876543210")).isEqualTo("+919876543210")
    @Test fun e164_international() = assertThat(e164India("+14155550123")).isEqualTo("+14155550123")
    @Test fun e164_landline() = assertThat(e164India("22334455")).isEqualTo("22334455")
    @Test fun e164_garbage_isNull() = assertThat(e164India("12345")).isNull()
    @Test fun e164_tenDigitsNotMobile_isNull() = assertThat(e164India("1234567890")).isNull()

    @Test fun spokenDigits_dropsCountryCode() = assertThat(spokenDigits("+919876543210")).isEqualTo("9 8 7 6 5 4 3 2 1 0")
    @Test fun spokenDigits_plain() = assertThat(spokenDigits("22334455")).isEqualTo("2 2 3 3 4 4 5 5")

    // ---- clock times
    @Test fun time_amWord() = assertThat(parseClockTime("set an alarm for 6 am")).isEqualTo(ClockTime(6, 0))
    @Test fun time_pmAddsTwelve() = assertThat(parseClockTime("alarm 7:30 pm")).isEqualTo(ClockTime(19, 30))
    @Test fun time_hindiEvening() = assertThat(parseClockTime("शाम 7:30 बजे")).isEqualTo(ClockTime(19, 30))
    @Test fun time_hindiMorning() = assertThat(parseClockTime("सुबह 6 बजे का अलार्म")).isEqualTo(ClockTime(6, 0))
    @Test fun time_gujaratiMorning() = assertThat(parseClockTime("સવારે 6 વાગ્યાનું એલાર્મ")).isEqualTo(ClockTime(6, 0))
    @Test fun time_gujaratiEvening() = assertThat(parseClockTime("સાંજે 5 વાગ્યે")).isEqualTo(ClockTime(17, 0))
    @Test fun time_twelveAmIsMidnight() = assertThat(parseClockTime("12 am")).isEqualTo(ClockTime(0, 0))
    @Test fun time_twelvePmIsNoon() = assertThat(parseClockTime("12 pm")).isEqualTo(ClockTime(12, 0))
    @Test fun time_dotSeparator() = assertThat(parseClockTime("6.30 am")).isEqualTo(ClockTime(6, 30))
    @Test fun time_devanagariDigits() = assertThat(parseClockTime("सुबह ६ बजे")).isEqualTo(ClockTime(6, 0))
    @Test fun time_noMarker_keepsHour() = assertThat(parseClockTime("alarm at 18:45")).isEqualTo(ClockTime(18, 45))
    @Test fun time_invalidHour_isNull() = assertThat(parseClockTime("alarm at 25")).isNull()
    @Test fun time_noNumber_isNull() = assertThat(parseClockTime("set an alarm")).isNull()

    // ---- durations
    @Test fun duration_minutes() = assertThat(parseDurationSeconds("set a timer for 10 minutes")).isEqualTo(600)
    @Test fun duration_hindiMinutes() = assertThat(parseDurationSeconds("10 मिनट का टाइमर लगाओ")).isEqualTo(600)
    @Test fun duration_gujaratiMinutes() = assertThat(parseDurationSeconds("10 મિનિટનું ટાઈમર મૂકો")).isEqualTo(600)
    @Test fun duration_seconds() = assertThat(parseDurationSeconds("timer 30 seconds")).isEqualTo(30)
    @Test fun duration_sumsParts() = assertThat(parseDurationSeconds("1 hour 30 minutes")).isEqualTo(5400)
    @Test fun duration_hindiHours() = assertThat(parseDurationSeconds("2 घंटे")).isEqualTo(7200)
    @Test fun duration_noNumber_isNull() = assertThat(parseDurationSeconds("set a timer")).isNull()
    @Test fun duration_numberWithoutUnit_isNull() = assertThat(parseDurationSeconds("timer 10")).isNull()

    // ---- choices
    @Test fun ordinal_first() = assertThat(ordinalChoice("the first one")).isEqualTo(1)
    @Test fun ordinal_hindiSecond() = assertThat(ordinalChoice("दूसरा वाला")).isEqualTo(2)
    @Test fun ordinal_gujaratiThird() = assertThat(ordinalChoice("ત્રીજો")).isEqualTo(3)
    @Test fun ordinal_digit() = assertThat(ordinalChoice("2")).isEqualTo(2)
    @Test fun ordinal_none_isNull() = assertThat(ordinalChoice("harsh patel")).isNull()
}
