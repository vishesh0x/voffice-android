package `in`.visheshraghuvanshi.voffice.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import androidx.core.net.toUri

/** The answers on the card, by the numbers of documents.core.reviewAskAnswered. */
internal enum class ReviewAnswer { RATE, NOT_NOW, NEVER }

/**
 * Asks for a rating on Google Play: a card in the list on Home, never over a file. When it shows is decided in the Rust core
 * (review_ask.rs). It opens the page of the app in the store, as Google says for a button (the in-app review window may show
 * nothing), and asks nothing about the opinion of the person before that.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewCard(onAnswer: (ReviewAnswer) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Star, null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.review_title), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(R.string.review_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                ExTonalButton(onClick = { onAnswer(ReviewAnswer.RATE) }) { Text(stringResource(R.string.review_rate)) }
                ExTextButton(onClick = { onAnswer(ReviewAnswer.NOT_NOW) }) { Text(stringResource(R.string.review_later)) }
                ExTextButton(onClick = { onAnswer(ReviewAnswer.NEVER) }) { Text(stringResource(R.string.review_never)) }
            }
        }
    }
}

private const val PLAY_STORE = "com.android.vending"

/** Whether Google Play installed the app: only then can the person rate it there. */
internal fun Context.fromPlayStore(): Boolean = runCatching {
    if (Build.VERSION.SDK_INT >= 30) packageManager.getInstallSourceInfo(packageName).installingPackageName
    else @Suppress("DEPRECATION") packageManager.getInstallerPackageName(packageName)
}.getOrNull() == PLAY_STORE

/** Opens the page of the app in Google Play, or in the browser; false when neither can. */
internal fun Context.openStorePage(): Boolean {
    val places = listOf(
        Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri()).setPackage(PLAY_STORE),
        Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$packageName".toUri()),
    )
    return places.any { try { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NEW_DOCUMENT)); true } catch (_: ActivityNotFoundException) { false } }
}
