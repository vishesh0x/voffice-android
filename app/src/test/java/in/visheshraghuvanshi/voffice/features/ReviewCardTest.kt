package `in`.visheshraghuvanshi.voffice.features

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.prefs
import `in`.visheshraghuvanshi.voffice.ui.ReviewAnswer
import `in`.visheshraghuvanshi.voffice.ui.ReviewCard
import `in`.visheshraghuvanshi.voffice.ui.fromPlayStore
import `in`.visheshraghuvanshi.voffice.ui.openStorePage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The card that asks for a rating: its three answers, its state, and the page that it opens. The rule has its tests in the core. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReviewCardTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun eachButtonGivesItsAnswer() {
        val got = ArrayList<ReviewAnswer>()
        rule.setContent { ReviewCard({ got += it }) }
        for (id in listOf(R.string.review_rate, R.string.review_later, R.string.review_never)) rule.onNodeWithText(ctx.getString(id)).assertIsDisplayed().performClick()
        assertEquals(listOf(ReviewAnswer.RATE, ReviewAnswer.NOT_NOW, ReviewAnswer.NEVER), got)
    }

    @Test fun aNewPersonIsNotAsked() = runBlocking {
        repeat(20) { ctx.prefs.reviewOpened() }
        assertFalse("many files on one day", ctx.prefs.reviewDue())
        ctx.prefs.reviewAnswered(ReviewAnswer.NEVER.ordinal)
        assertFalse(ctx.prefs.reviewDue())
    }

    @Test fun onlyAnInstallFromGooglePlayCanRate() {
        assertFalse(ctx.fromPlayStore())
        assertTrue(ctx.openStorePage())
        assertEquals(Uri.parse("market://details?id=${ctx.packageName}"), shadowOf(ctx as android.app.Application).nextStartedActivity.data)
    }
}
