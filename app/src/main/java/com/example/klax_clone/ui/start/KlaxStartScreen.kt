package com.example.klax_clone.ui.start

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.klax_clone.R
import com.example.klax_clone.ui.theme.Klax_cloneTheme
import kotlin.random.Random

private val BannerGold = Color(0xFFFFD53D)
private val BannerAmber = Color(0xFFE08B14)
private val HudDarkGlass = Color(0xCC0D111A)
private val PlayGreen = Color(0xFF0E6829)
private val PlayGreenBorder = Color(0xFF5BFF89)
private val NeonCyan = Color(0xFF39E5FF)

data class StartWaveOption(
    val waveNumber: Int,
    val bonusThousands: Int?,
    val maxDrops: Int,
    val klaxsToGo: Int,
)

private val StartWaveOptions = listOf(
    StartWaveOption(waveNumber = 1, bonusThousands = null, maxDrops = 3, klaxsToGo = 3),
    StartWaveOption(waveNumber = 6, bonusThousands = 10, maxDrops = 4, klaxsToGo = 10),
    StartWaveOption(waveNumber = 11, bonusThousands = 25, maxDrops = 5, klaxsToGo = 15),
)

private fun initialAttractBricks(): List<RampBrick> = listOf(
    RampBrick(id = 1, lane = 1, color = KlaxBlockPalette.YELLOW, progress = 0.22f, tumblePhase = 0.08f),
    RampBrick(id = 2, lane = 3, color = KlaxBlockPalette.CYAN, progress = 0.50f, tumblePhase = 0.19f),
    RampBrick(id = 3, lane = 4, color = KlaxBlockPalette.ORANGE, progress = 0.80f, tumblePhase = 0.36f),
    RampBrick(id = 4, lane = 2, color = KlaxBlockPalette.MAGENTA, progress = 1.00f, fallTime = 0.16f, tumblePhase = 0.62f),
)

@Composable
fun KlaxStartScreen(
    modifier: Modifier = Modifier,
    highScore: Int = 296_535,
    onStartWave: (StartWaveOption) -> Unit = {},
) {
    var selectedWaveIndex by remember { mutableIntStateOf(0) }
    var startNoticeWave by remember { mutableStateOf<Int?>(null) }
    var rampBricks by remember { mutableStateOf(initialAttractBricks()) }

    val selectedWave = StartWaveOptions[selectedWaveIndex]
    val lifecycleOwner = LocalLifecycleOwner.current

    // Pause attract-mode physics cleanly whenever the Activity leaves STARTED state
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var nextId = 5
            var spawnCountdown = 0.75f
            var lastFrameNanos = 0L

            while (true) {
                withFrameNanos { frameNanos ->
                    if (lastFrameNanos == 0L) {
                        lastFrameNanos = frameNanos
                        return@withFrameNanos
                    }
                    val dt = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    lastFrameNanos = frameNanos

                    val step = advanceAttractBricks(
                        bricks = rampBricks,
                        dt = dt,
                        spawnCountdown = spawnCountdown,
                        nextId = nextId,
                    )
                    rampBricks = step.bricks
                    spawnCountdown = step.spawnCountdown
                    nextId = step.nextId
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.bg_klax_forest),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x8807090F),
                            Color(0x2807090F),
                            Color(0x6607090F),
                            Color(0xB806080E),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopArcadeHud(highScore = highScore)

            // Defer reading rampBricks into the draw lambda so animation ticks skip recomposition
            KlaxPlayfieldCanvas(
                rampBricksProvider = { rampBricks },
                waveNumber = selectedWave.waveNumber,
                maxDrops = selectedWave.maxDrops,
                klaxsToGo = selectedWave.klaxsToGo,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 6.dp, bottom = 8.dp),
            )

            StartControlsDock(
                selectedWaveIndex = selectedWaveIndex,
                selectedWave = selectedWave,
                startNoticeWave = startNoticeWave,
                onSelectWave = { index ->
                    selectedWaveIndex = index
                    startNoticeWave = null
                },
                onStartClick = {
                    startNoticeWave = selectedWave.waveNumber
                    onStartWave(selectedWave)
                },
            )
        }
    }
}

private data class AttractStepResult(
    val bricks: List<RampBrick>,
    val spawnCountdown: Float,
    val nextId: Int,
)

private fun advanceAttractBricks(
    bricks: List<RampBrick>,
    dt: Float,
    spawnCountdown: Float,
    nextId: Int,
): AttractStepResult {
    var currentId = nextId
    var countdown = spawnCountdown - dt
    var lane0Busy = false
    var lane1Busy = false
    var lane2Busy = false
    var lane3Busy = false
    var lane4Busy = false

    val updated = ArrayList<RampBrick>(bricks.size + 1)
    for (i in bricks.indices) {
        val brick = bricks[i]
        val nextBrick = if (brick.progress < 1f) {
            val newProgress = brick.progress + (brick.speed * dt)
            val newTumble = brick.tumblePhase + (dt * 1.45f)
            if (newProgress >= 1f) {
                brick.copy(progress = 1f, fallTime = 0.001f, tumblePhase = newTumble)
            } else {
                if (newProgress < 0.24f) {
                    when (brick.lane) {
                        0 -> lane0Busy = true
                        1 -> lane1Busy = true
                        2 -> lane2Busy = true
                        3 -> lane3Busy = true
                        4 -> lane4Busy = true
                    }
                }
                brick.copy(progress = newProgress, tumblePhase = newTumble)
            }
        } else {
            val newFallTime = brick.fallTime + dt
            if (newFallTime < 0.72f) {
                brick.copy(fallTime = newFallTime, tumblePhase = brick.tumblePhase + (dt * 2.6f))
            } else {
                null
            }
        }
        if (nextBrick != null) updated.add(nextBrick)
    }

    if (countdown <= 0f) {
        val openLanes = buildList(5) {
            if (!lane0Busy) add(0)
            if (!lane1Busy) add(1)
            if (!lane2Busy) add(2)
            if (!lane3Busy) add(3)
            if (!lane4Busy) add(4)
        }
        if (openLanes.isNotEmpty()) {
            val palette = KlaxBlockPalette.entries
            updated.add(
                RampBrick(
                    id = currentId++,
                    lane = openLanes[Random.nextInt(openLanes.size)],
                    color = palette[Random.nextInt(palette.size)],
                    progress = 0.02f,
                    tumblePhase = Random.nextFloat(),
                    speed = 0.24f + (Random.nextFloat() * 0.08f),
                ),
            )
        }
        countdown = 0.65f + (Random.nextFloat() * 0.65f)
    }

    return AttractStepResult(bricks = updated, spawnCountdown = countdown, nextId = currentId)
}

@Composable
private fun TopArcadeHud(highScore: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier
                .arcadePlaque(borderColor = BannerAmber.copy(alpha = 0.7f), cornerRadius = 10.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = stringResource(R.string.hud_player_one),
                color = Color(0xFFFF6B6B),
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.2.sp,
            )
            Text(
                text = "0",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
            )
        }

        Surface(
            color = HudDarkGlass,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.2.dp, NeonCyan.copy(alpha = 0.65f)),
            modifier = Modifier.padding(top = 2.dp),
        ) {
            Text(
                text = stringResource(R.string.title_klax),
                color = BannerGold,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = 4.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }

        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.verticalGradient(colors = listOf(BannerGold, BannerAmber)))
                .border(1.5.dp, Color(0xFFFFF0A8), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text(
                text = stringResource(R.string.hud_high_score),
                color = Color(0xFF2B1200),
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
            )
            Text(
                text = "%,d".format(highScore),
                color = Color(0xFF1A0900),
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun StartControlsDock(
    selectedWaveIndex: Int,
    selectedWave: StartWaveOption,
    startNoticeWave: Int?,
    onSelectWave: (Int) -> Unit,
    onStartClick: () -> Unit,
) {
    val selectedWaveLabel = stringResource(R.string.wave_label_format, selectedWave.waveNumber)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .arcadePlaque(borderColor = Color(0xFF4D5E70), cornerRadius = 16.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StartWaveOptions.forEachIndexed { index, option ->
                val selected = index == selectedWaveIndex
                val subtitle = if (option.bonusThousands != null) {
                    stringResource(R.string.wave_bonus_drops_format, option.bonusThousands, option.maxDrops)
                } else {
                    stringResource(R.string.wave_drops_format, option.maxDrops)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .arcadePlaque(
                            backgroundColor = if (selected) Color(0xFF233247) else Color(0x99121722),
                            borderColor = if (selected) BannerGold else Color(0xFF3E4A59),
                            borderWidth = if (selected) 1.5.dp else 1.dp,
                            cornerRadius = 10.dp,
                        )
                        .clickable { onSelectWave(index) }
                        .padding(vertical = 7.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.wave_label_format, option.waveNumber),
                        color = if (selected) BannerGold else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = subtitle,
                        color = if (selected) NeonCyan else Color(0xFFB3C0CF),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = onStartClick,
            modifier = Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PlayGreen,
                contentColor = Color.White,
            ),
            border = BorderStroke(1.5.dp, PlayGreenBorder),
        ) {
            Text(
                text = stringResource(R.string.action_start_wave, selectedWaveLabel),
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.8.sp,
            )
        }

        if (startNoticeWave != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.start_notice_format, startNoticeWave),
                color = PlayGreenBorder,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun Modifier.arcadePlaque(
    borderColor: Color,
    backgroundColor: Color = HudDarkGlass,
    borderWidth: Dp = 1.dp,
    cornerRadius: Dp = 10.dp,
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .clip(shape)
        .background(backgroundColor)
        .border(borderWidth, borderColor, shape)
}

@Preview(
    name = "Klax Start Screen (21st Century)",
    device = "spec:width=412dp,height=915dp,dpi=420",
    showSystemUi = true,
)
@Composable
private fun KlaxStartScreenPreview() {
    Klax_cloneTheme(darkTheme = true, dynamicColor = false) {
        KlaxStartScreen()
    }
}
