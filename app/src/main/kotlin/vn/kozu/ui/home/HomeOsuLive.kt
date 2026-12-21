package vn.kozu.ui.home

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import vn.kozu.R
import vn.kozu.data.remote.osu.OsuFriend
import vn.kozu.ui.components.SectionHeader
import vn.kozu.ui.components.bounceClick

private fun Context.openUrl(url: String) {
    runCatching {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Friends of the signed-in player, online ones first, like the dashboard on osu.ppy.sh. */
@Composable
internal fun HomeFriendsSection(friends: List<OsuFriend>) {
    if (friends.isEmpty()) return
    val context = LocalContext.current
    val online = friends.count { it.online }
    Column {
        SectionHeader(title = stringResource(R.string.home_friends_title))
        Text(
            text = pluralStringResource(R.plurals.home_friends_online, online, online),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(friends.take(MAX_FRIENDS), key = { it.id }) { friend ->
                Column(
                    modifier = Modifier.width(68.dp).bounceClick(pressedScale = 0.94f) { context.openUrl(friend.url) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(60.dp)) {
                        AsyncImage(
                            model = friend.avatarUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier.fillMaxWidth()
                                    .height(60.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        )
                        Box(
                            Modifier.align(Alignment.BottomEnd)
                                .size(16.dp)
                                .background(MaterialTheme.colorScheme.surface, CircleShape)
                                .padding(3.dp)
                                .background(
                                    if (friend.online) Color(0xFF4CAF50)
                                    else MaterialTheme.colorScheme.outline,
                                    CircleShape,
                                ),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = friend.username,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private const val MAX_FRIENDS = 24
