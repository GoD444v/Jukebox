package jukebox.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import jukebox.music.data.listen.ListenClient
import jukebox.music.data.listen.MessageTypes
import jukebox.music.data.listen.CreateRoomPayload
import jukebox.music.data.listen.JoinRoomPayload
import jukebox.music.data.listen.SyncManager
import jukebox.music.data.listen.encodeMessage
import jukebox.music.data.listen.payloadOf
import jukebox.music.data.listen.ProtoWire
import jukebox.music.data.listen.RoomCreatedPayload
import jukebox.music.data.listen.JoinApprovedPayload
import jukebox.music.data.listen.JoinRejectedPayload
import jukebox.music.data.listen.ErrorPayload
import jukebox.music.data.listen.UserJoinedPayload
import jukebox.music.data.listen.UserLeftPayload
import jukebox.music.data.listen.ApproveJoinPayload
import jukebox.music.data.listen.RejectJoinPayload
import jukebox.music.data.listen.JoinRequestPayload
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.TextGrey

@Composable
fun ListenTogetherScreen(
    client: ListenClient,
    syncManager: SyncManager,
    onBack: () -> Unit
) {
    val glassOn = glassEnabled()
    var roomCode by remember { mutableStateOf(syncManager.roomCode) }
    var joinCode by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    val isInRoomState = remember { mutableStateOf(syncManager.inRoom) }
    var isInRoom by isInRoomState
    var users by remember { mutableStateOf(syncManager.roomUsers) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isConnecting by remember { mutableStateOf(false) }
    // What we're waiting on — "create" (server answers instantly) or "join"
    // (a human host has to approve, so no timeout applies).
    var pendingAction by remember { mutableStateOf("") }
    var connectionTimeout by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Backing out with no room must drop the socket: the server keeps a pending
    // join request as long as the connection lives, and an orphaned connection
    // would answer the NEXT join with "you already have a pending join request".
    DisposableEffect(Unit) {
        onDispose {
            if (!isInRoomState.value) {
                syncManager.stop()
                client.disconnect()
            }
        }
    }

    // Create gets a 10s watchdog. Join deliberately has none: quitting the wait
    // and re-tapping sent a second join_room under the still-pending first one.
    LaunchedEffect(isConnecting, pendingAction) {
        if (isConnecting && pendingAction == "create") {
            connectionTimeout = false
            kotlinx.coroutines.delay(10_000)
            if (isConnecting) {
                connectionTimeout = true
                isConnecting = false
                pendingAction = ""
                errorMessage = "Server did not respond. Try again."
            }
        }
    }

    // Listen for server responses — collect in a LaunchedEffect so state updates
    // reach the UI. MainScope().launch was fire-and-forget and never triggered recomposition.
    LaunchedEffect(client) {
        client.messages.collect { raw ->
            // Server may respond with Protobuf binary (first byte != '{') — don't crash
            if (raw.isNotEmpty() && raw[0] == '{') {
                val msg = jukebox.music.data.listen.parseMessage(raw) ?: return@collect
                when (msg.type) {
                MessageTypes.ROOM_CREATED -> {
                    val payload = msg.payloadOf<RoomCreatedPayload>() ?: return@collect
                    roomCode = payload.roomCode
                    isInRoom = true
                    isConnecting = false
                    pendingAction = ""
                    users = listOf(username)
                    // Room state lives in the SyncManager so re-entering the
                    // screen still shows the room.
                    syncManager.inRoom = true
                    syncManager.roomCode = payload.roomCode
                    syncManager.roomUsers = users
                    // Host role starts the moment the room exists
                    syncManager.startAsHost()
                }
                MessageTypes.JOIN_APPROVED -> {
                    val payload = msg.payloadOf<JoinApprovedPayload>() ?: return@collect
                    roomCode = payload.roomCode.ifBlank { payload.state.roomCode }
                    isInRoom = true
                    isConnecting = false
                    pendingAction = ""
                    users = payload.state.users.map { it.username }
                    syncManager.inRoom = true
                    syncManager.roomCode = roomCode
                    syncManager.roomUsers = users
                    syncManager.startAsGuest()
                }
                MessageTypes.JOIN_REJECTED -> {
                    val payload = msg.payloadOf<JoinRejectedPayload>()
                    errorMessage = if (payload?.reason?.isBlank() != false) {
                        "Join request was rejected"
                    } else {
                        "Join request was rejected: ${payload.reason}"
                    }
                    isConnecting = false
                    pendingAction = ""
                }
                MessageTypes.USER_JOINED -> {
                    msg.payloadOf<UserJoinedPayload>()?.let { joined ->
                        if (joined.username.isNotBlank() && joined.username !in users) {
                            users = users + joined.username
                            syncManager.roomUsers = users
                        }
                    }
                }
                MessageTypes.USER_LEFT -> {
                    msg.payloadOf<UserLeftPayload>()?.let { left ->
                        users = users.filter { it != left.username }
                        syncManager.roomUsers = users
                        // A user who left can no longer have an open join request
                        left.userId.takeIf { it.isNotBlank() }?.let { syncManager.removeJoinRequest(it) }
                    }
                }
                MessageTypes.ERROR -> {
                    val payload = msg.payloadOf<ErrorPayload>()
                    errorMessage = payload?.message?.takeIf { it.isNotBlank() } ?: "Server error"
                    isConnecting = false
                    pendingAction = ""
                }
                else -> { /* sync frames are handled by SyncManager */ }
                }
            } else {
                // Protobuf binary response — show a generic error for now
                errorMessage = "Server rejected the message format"
                isConnecting = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // The floating bars overlay the bottom of the screen: without
            // this the Leave button sat behind the mini player/nav bar and
            // could not be tapped.
            .padding(
                top = 16.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = 16.dp + jukebox.music.ui.components.LocalBarsBottomPadding.current
            )
    ) {
        // Back button — chunky 3D Vox style
        Box(
            modifier = Modifier.clickable(onClick = onBack)
        ) {
            if (!glassOn) {
                Box(
                    modifier = Modifier
                        .offset(x = 4.dp, y = 4.dp)
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.outline)
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.primary))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (!isInRoom) {
            // Header
            Text(
                "Listen Together",
                fontWeight = FontWeight.Black,
                fontSize = 24.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                "Create a room and share the code, or join a friend's room.",
                fontSize = 14.sp,
                color = TextGrey()
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Username field
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Your name") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Create Room — chunky 3D button with shadow
            if (isConnecting) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (pendingAction == "join") "Waiting for the host to approve…" else "Connecting…",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = TextGrey()
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            isConnecting = true
                            errorMessage = null
                            pendingAction = "create"
                            client.connect()
                            client.sendFrame(
                                MessageTypes.CREATE_ROOM,
                                json = { encodeMessage(MessageTypes.CREATE_ROOM, CreateRoomPayload(username = username)) },
                                proto = { ProtoWire.encodeCreateRoom(username) }
                            )
                        }
                ) {
                    if (!glassOn) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .offset(x = 4.dp, y = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.outline)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.tertiary))
                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("CREATE ROOM", fontWeight = FontWeight.Black, fontSize = 16.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text("— or join a room —", fontSize = 12.sp, color = TextGrey())

            Spacer(modifier = Modifier.height(12.dp))

            // Join code field
            OutlinedTextField(
                value = joinCode,
                onValueChange = { joinCode = it.uppercase() },
                label = { Text("Room code") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Join Room — chunky 3D button with shadow (locked while any request is in flight)
            val joinDisabled = isConnecting
            if (joinDisabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val waitingText =
                        if (pendingAction == "join") "Waiting for the host to approve…"
                        else "Connecting…"
                    Text(
                        waitingText,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = TextGrey()
                    )
                }
            } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (joinCode.isBlank()) {
                            errorMessage = "Enter the room code first"
                        } else {
                            isConnecting = true
                            errorMessage = null
                            pendingAction = "join"
                            client.connect()
                            client.sendFrame(
                                MessageTypes.JOIN_ROOM,
                                json = {
                                    encodeMessage(MessageTypes.JOIN_ROOM, JoinRoomPayload(roomCode = joinCode.trim(), username = username))
                                },
                                proto = { ProtoWire.encodeJoinRoom(joinCode.trim(), username) }
                            )
                        }
                    }
            ) {
                if (!glassOn) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .offset(x = 4.dp, y = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.outline)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.secondary))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("JOIN ROOM", fontWeight = FontWeight.Black, fontSize = 16.sp)
                }
            }
            } // unlock join when nothing is pending

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(errorMessage!!, fontSize = 14.sp, color = MaterialTheme.colorScheme.error)
            }
        } else {
            // In a room
            Text(
                "Room: $roomCode",
                fontWeight = FontWeight.Black,
                fontSize = 24.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            // QR invite (Laya-style generate-only): encodes the join deep
            // link; scanning it with the camera app opens Jukebox here.
            if (roomCode?.isNotBlank() == true) {
                Spacer(modifier = Modifier.height(14.dp))
                val qrBitmap = remember(roomCode) {
                    runCatching {
                        val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
                            "jukebox://listen/$roomCode",
                            com.google.zxing.BarcodeFormat.QR_CODE,
                            512, 512
                        )
                        val bmp = android.graphics.Bitmap.createBitmap(512, 512, android.graphics.Bitmap.Config.ARGB_8888)
                        for (x in 0 until 512) {
                            for (y in 0 until 512) {
                                bmp.setPixel(
                                    x, y,
                                    if (matrix.get(x, y)) android.graphics.Color.BLACK
                                    else android.graphics.Color.WHITE
                                )
                            }
                        }
                        bmp
                    }.getOrNull()
                }
                if (qrBitmap != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(android.graphics.Color.WHITE.let { androidx.compose.ui.graphics.Color(it) })
                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        androidx.compose.foundation.Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR code to join room $roomCode",
                            modifier = Modifier.size(180.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Scan to join this room",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                "In the room:",
                fontWeight = FontWeight.Black,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Join requests need a human decision — approve or decline each one
            val joinRequests by syncManager.joinRequests.collectAsState()
            joinRequests.forEach { request ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Text(
                        "${request.username} wants to join",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clickable {
                                client.sendFrame(
                                    MessageTypes.APPROVE_JOIN,
                                    json = { encodeMessage(MessageTypes.APPROVE_JOIN, ApproveJoinPayload(userId = request.userId)) },
                                    proto = { ProtoWire.encodeApproveJoin(request.userId) }
                                )
                                syncManager.removeJoinRequest(request.userId)
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .border(if (glassOn) GlassEdgeWidth else 2.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("APPROVE", fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clickable {
                                client.sendFrame(
                                    MessageTypes.REJECT_JOIN,
                                    json = { encodeMessage(MessageTypes.REJECT_JOIN, RejectJoinPayload(userId = request.userId, reason = "Request declined")) },
                                    proto = { ProtoWire.encodeRejectJoin(request.userId, "Request declined") }
                                )
                                syncManager.removeJoinRequest(request.userId)
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .border(if (glassOn) GlassEdgeWidth else 2.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("DENY", fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                }
            }

            users.forEach { user ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(8.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.secondary))
                            .border(if (glassOn) GlassEdgeWidth else 2.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(user, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Leave — chunky 3D button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        syncManager.stop()
                        syncManager.clearRoom()
                        client.disconnect()
                        isInRoom = false
                        roomCode = null
                        users = emptyList()
                    }
            ) {
                if (!glassOn) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .offset(x = 4.dp, y = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.outline)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.primary))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("LEAVE ROOM", fontWeight = FontWeight.Black, fontSize = 16.sp)
                }
            }
        }
    }
}
