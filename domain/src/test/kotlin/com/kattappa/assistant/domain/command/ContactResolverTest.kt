package com.kattappa.assistant.domain.command

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.testing.FakeAliasStore
import com.kattappa.assistant.core.testing.FakeContactDirectory
import com.kattappa.assistant.domain.text.Icu4jTransliterator
import com.kattappa.assistant.domain.text.NameMatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ContactResolverTest {
    private fun contact(key: String, name: String, vararg numbers: PhoneNumber, nicknames: List<String> = emptyList()) =
        ContactEntry(key, name, nicknames, numbers.toList())

    private fun mobile(n: String, primary: Boolean = false) = PhoneNumber(n, "Mobile", primary)

    private val harsh = contact("k-harsh", "Harsh Patel", mobile("98765 43210"))
    private val rajesh = contact("k-rajesh", "Rajesh Patel", mobile("+91 91234 56789"), nicknames = listOf("Dad"))
    private val directory = FakeContactDirectory(listOf(harsh, rajesh))
    private val matcher = NameMatcher(Icu4jTransliterator)

    private fun resolver(aliases: FakeAliasStore = FakeAliasStore(), dir: FakeContactDirectory = directory) =
        ContactResolver(dir, aliases, matcher)

    @Test fun noPermission_isNotNotFound() = runTest {
        val r = resolver(dir = FakeContactDirectory(listOf(harsh), permission = false))
        assertThat(r.resolve("harsh")).isEqualTo(ContactResolution.NoPermission)
    }

    @Test fun firstName_findsTheContact_andNormalisesTheNumber() = runTest {
        val result = resolver().resolve("Harsh") as ContactResolution.Found
        assertThat(result.contact.lookupKey).isEqualTo(harsh.lookupKey)
        assertThat(result.number).isEqualTo(PhoneNumber("+919876543210", "Mobile", false))
    }

    @Test fun devanagariName_matches() = runTest {
        assertThat((resolver().resolve("हर्ष") as ContactResolution.Found).contact.lookupKey).isEqualTo(harsh.lookupKey)
    }

    @Test fun gujaratiName_matches() = runTest {
        assertThat((resolver().resolve("હર્ષ") as ContactResolution.Found).contact.lookupKey).isEqualTo(harsh.lookupKey)
    }

    @Test fun fullName_matches() = runTest {
        assertThat((resolver().resolve("harsh patel") as ContactResolution.Found).contact.lookupKey).isEqualTo(harsh.lookupKey)
    }

    @Test fun nickname_matches() = runTest {
        assertThat((resolver().resolve("dad") as ContactResolution.Found).contact.lookupKey).isEqualTo(rajesh.lookupKey)
    }

    @Test fun twoHarsh_askWhich() = runTest {
        val other = contact("k-harsh2", "Harsh Shah", mobile("99887 76655"))
        val r = resolver(dir = FakeContactDirectory(listOf(harsh, other)))
        assertThat(r.resolve("harsh")).isEqualTo(ContactResolution.ChooseContact(listOf(harsh, other)))
    }

    @Test fun relationshipAlias_usesItsSavedNumber() = runTest {
        val aliases = FakeAliasStore(contacts = listOf(ContactAlias("Papa", "k-rajesh", "Rajesh Patel", "+919000000001")))
        val result = resolver(aliases).resolve("papa") as ContactResolution.Found
        assertThat(result.contact.lookupKey).isEqualTo(rajesh.lookupKey)
        assertThat(result.number).isEqualTo(PhoneNumber("+919000000001", "", false))
    }

    @Test fun relationshipAlias_inDevanagari() = runTest {
        val aliases = FakeAliasStore(contacts = listOf(ContactAlias("पापा", "k-rajesh", "Rajesh Patel", null)))
        assertThat((resolver(aliases).resolve("पापा") as ContactResolution.Found).contact.lookupKey).isEqualTo(rajesh.lookupKey)
    }

    @Test fun relationshipAlias_savedNumberMatchesOneOfTheContactsNumbers() = runTest {
        val aliases = FakeAliasStore(contacts = listOf(ContactAlias("papa", "k-rajesh", "Rajesh Patel", "9123456789")))
        val result = resolver(aliases).resolve("papa") as ContactResolution.Found
        assertThat(result.number).isEqualTo(PhoneNumber("+919123456789", "Mobile", false))
    }

    @Test fun relationshipAlias_contactGone_butNumberKnown_stillDials() = runTest {
        val aliases = FakeAliasStore(contacts = listOf(ContactAlias("papa", "k-gone", "Old Papa", "+919000000001")))
        val result = resolver(aliases).resolve("papa") as ContactResolution.Found
        assertThat(result.number.number).isEqualTo("+919000000001")
        assertThat(result.contact.displayName).isEqualTo("Old Papa")
    }

    @Test fun relationshipAlias_contactGone_noNumber_isIgnored() = runTest {
        val aliases = FakeAliasStore(contacts = listOf(ContactAlias("papa", "k-gone", "Old Papa", null)))
        assertThat(resolver(aliases).resolve("papa")).isEqualTo(ContactResolution.NotFound("papa"))
    }

    @Test fun severalNumbers_askWhich() = runTest {
        val multi = contact("k-multi", "Meera Joshi", mobile("98111 22233"), PhoneNumber("0221234567", "Work", false))
        val result = resolver(dir = FakeContactDirectory(listOf(multi))).resolve("meera")
        assertThat(result).isInstanceOf(ContactResolution.ChooseNumber::class.java)
        assertThat((result as ContactResolution.ChooseNumber).contact.numbers.map { it.label to it.number })
            .containsExactly("Mobile" to "+919811122233", "Work" to "0221234567").inOrder()
    }

    @Test fun primaryNumber_isUsedWithoutAsking() = runTest {
        val multi = contact("k-multi", "Meera Joshi", mobile("98111 22233"), PhoneNumber("98999 88877", "Work", primary = true))
        val result = resolver(dir = FakeContactDirectory(listOf(multi))).resolve("meera") as ContactResolution.Found
        assertThat(result.number).isEqualTo(PhoneNumber("+919899988877", "Work", true))
    }

    @Test fun theSameNumberTwice_isNotAQuestion() = runTest {
        val twice = contact("k-twice", "Meera Joshi", mobile("98111 22233"), PhoneNumber("+91 98111 22233", "Home", false))
        assertThat(resolver(dir = FakeContactDirectory(listOf(twice))).resolve("meera")).isInstanceOf(ContactResolution.Found::class.java)
    }

    @Test fun numbersThatAreNotIndianMobiles_loseTheirFormatting_soTheyCanBeDialled() = runTest {
        val landline = contact("k-land", "Office", PhoneNumber("022 1234567", "Work", false), PhoneNumber("(022) 765-4321", "Home", true))
        val result = resolver(dir = FakeContactDirectory(listOf(landline))).resolve("office") as ContactResolution.Found
        assertThat(result.number).isEqualTo(PhoneNumber("0227654321", "Home", true))
        assertThat(result.contact.numbers.map { it.number }).containsExactly("0221234567", "0227654321")
    }

    @Test fun numberFor_afterChoosingAContact() = runTest {
        val multi = contact("k-multi", "Meera Joshi", mobile("98111 22233"), PhoneNumber("0221234567", "Work", false))
        assertThat(resolver().numberFor(multi)).isInstanceOf(ContactResolution.ChooseNumber::class.java)
        assertThat(resolver().numberFor(harsh)).isInstanceOf(ContactResolution.Found::class.java)
    }

    @Test fun mishearing_isOnlyASuggestion() = runTest {
        assertThat(resolver().resolve("harsj")).isEqualTo(ContactResolution.Suggest("harsj", harsh))
    }

    @Test fun mummyVsMommy_isASuggestion() = runTest {
        val mommy = contact("k-mommy", "Mommy", mobile("98000 11122"))
        assertThat(resolver(dir = FakeContactDirectory(listOf(mommy))).resolve("mummy"))
            .isEqualTo(ContactResolution.Suggest("mummy", mommy))
    }

    @Test fun unknownName_isNotFound() = runTest {
        assertThat(resolver().resolve("nobody")).isEqualTo(ContactResolution.NotFound("nobody"))
    }

    @Test fun blank_isNotFound() = runTest {
        assertThat(resolver().resolve("   ")).isEqualTo(ContactResolution.NotFound(""))
    }

    private val plainHarsh = contact("k-h1", "Harsh", mobile("90000 00001"))
    private val harshDelhi = contact("k-h2", "Harsh Delhi", mobile("90000 00002"))
    private val harshKanada = contact("k-h3", "Harsh Kanada MGC", mobile("90000 00003"))

    @Test fun exactFullName_winsOverLongerNamesThatStartWithIt() = runTest {
        val dir = FakeContactDirectory(listOf(harshDelhi, plainHarsh, harshKanada))
        assertThat((resolver(dir = dir).resolve("Harsh") as ContactResolution.Found).contact.lookupKey).isEqualTo("k-h1")
        assertThat((resolver(dir = dir).resolve("Harsh Delhi") as ContactResolution.Found).contact.lookupKey).isEqualTo("k-h2")
    }

    @Test fun exactFullName_beatsANicknameSeveralContactsShare() = runTest {
        val delhi = contact("k-h2", "Harsh Delhi", mobile("90000 00002"), nicknames = listOf("Harsh"))
        val kanada = contact("k-h3", "Harsh Kanada MGC", mobile("90000 00003"), nicknames = listOf("Harsh"))
        val dir = FakeContactDirectory(listOf(delhi, plainHarsh, kanada))
        assertThat((resolver(dir = dir).resolve("Harsh") as ContactResolution.Found).contact.lookupKey).isEqualTo("k-h1")
    }
}
