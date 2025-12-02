package io.github.conno2429.cobblemonbattleconditions.client

import com.cobblemon.mod.common.api.gui.blitk
import com.cobblemon.mod.common.api.text.bold
import com.cobblemon.mod.common.api.text.strikethrough
import com.cobblemon.mod.common.api.text.text
import com.cobblemon.mod.common.client.CobblemonClient
import com.cobblemon.mod.common.client.CobblemonResources
import com.cobblemon.mod.common.client.render.drawScaledText
import io.github.conno2429.cobblemonbattleconditions.battle.BattleSideData
import io.github.conno2429.cobblemonbattleconditions.battle.ConditionsData
import io.github.conno2429.cobblemonbattleconditions.battle.WeatherTracker
import io.github.conno2429.cobblemonbattleconditions.util.extensions.colorSort
import io.github.conno2429.cobblemonbattleconditions.util.extensions.toPossessive
import io.github.conno2429.cobblemonbattleconditions.util.extensions.withRgb
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.resources.ResourceLocation
import org.lwjgl.glfw.GLFW

object BattleConditionsOverlay {
    var isActor: Boolean? = null
    var currentConditionsData: ConditionsData? = null

    val screenWidth: Int
        get() = Minecraft.getInstance().window.guiScaledWidth

    val screenHeight: Int
        get() = Minecraft.getInstance().window.guiScaledHeight

    const val TEXTURE_WIDTH = 169;
    const val TEXTURE_HEIGHT = 101;

    val defaultX: Double
        get() = (screenWidth - 181).toDouble()

    val defaultY: Double
        get() = ((screenHeight - TEXTURE_HEIGHT) / 2).toDouble()

    var posX: Double = defaultX
        get() {
            val maxX = screenWidth - TEXTURE_WIDTH - 12
            return field.coerceIn(12.0, maxX.toDouble())
        }

    var posY: Double = defaultY
        get() {
            val maxY = screenHeight - TEXTURE_HEIGHT - 12
            return field.coerceIn(12.0, maxY.toDouble())
        }

    private const val BAR_HEIGHT = 6

    private var dragging = false
    private var dragOffsetX = 0.0
    private var dragOffsetY = 0.0

    fun onBattleDataReceived(isActorFromPacket: Boolean, conditionsData: ConditionsData) {
        isActor = isActorFromPacket
        currentConditionsData = conditionsData
    }

    private fun isInsideTopBar(mouseX: Double, mouseY: Double): Boolean {
        val x = posX
        val y = posY
        val inside = mouseX >= x &&
                mouseX <= x + TEXTURE_WIDTH &&
                mouseY >= y &&
                mouseY <= y + BAR_HEIGHT

        return inside
    }

    private fun updateDrag() {
        val mc = Minecraft.getInstance()
        val window = mc.window
        val mouse = mc.mouseHandler

        val mouseX = mouse.xpos() * window.guiScaledWidth / window.width.toDouble()
        val mouseY = mouse.ypos() * window.guiScaledHeight / window.height.toDouble()

        val leftDown = GLFW.glfwGetMouseButton(window.window, GLFW.GLFW_MOUSE_BUTTON_1) == GLFW.GLFW_PRESS
        val inTopBar = isInsideTopBar(mouseX, mouseY)

        if (!dragging && leftDown && inTopBar) {
            dragging = true
            dragOffsetX = mouseX - posX
            dragOffsetY = mouseY - posY
        }

        if (dragging && leftDown) {
            val newX = mouseX - dragOffsetX
            val newY = mouseY - dragOffsetY

            posX = newX
            posY = newY
        }

        if (dragging && !leftDown) {
            dragging = false
        }
    }

    fun renderConditionsOverlay(context: GuiGraphics) {
        updateDrag()

        val textureLocation = ResourceLocation.fromNamespaceAndPath("cobblemon", "textures/gui/battle/battle_log_expanded.png");

        val x = posX.toInt()
        val y = posY.toInt()

        val opacity = CobblemonClient.battleOverlay.opacity

        val font = CobblemonResources.DEFAULT_LARGE

        val alpha = (opacity * 255).toInt() shl 24
        val color = 0x00FFFFFF or alpha

        val textX = x + 10;
        val textY = y + 8;
        val lineHeight = 10;

        blitk(
            context.pose(),
            textureLocation,
            x,
            y,
            TEXTURE_HEIGHT,
            TEXTURE_WIDTH,
            0,
            0,
            TEXTURE_WIDTH,
            TEXTURE_HEIGHT,
            0,
            1,
            1,
            1,
            opacity,
            true,
            1.0f
        )
        context.enableScissor(x + 5, y + 6, x + 174, y + 98);

        var displayList = mutableListOf<MutableComponent>()

        currentConditionsData?.let { battleData ->
            val legendList = setLegend(battleData)
            displayList = legendList

            val weatherComponent = resolveWeatherTurns(battleData.weatherTracker)
            displayList.add(weatherComponent)

            for ((effect, turnCounter) in battleData.fieldList) {
                val fieldComponent = resolveFieldTurns(effect, turnCounter)
                displayList.add(fieldComponent)
            }

            for (sideData in battleData.sideList) {
                val sideComponent: Component
                if (sideData.effect.contains("Spikes") || sideData.effect == "Sticky Web" || sideData.effect == "Stealth Rock") {
                    sideComponent = resolveHazards(sideData)
                } else {
                    sideComponent = resolveSideTurns(sideData)
                }
                displayList.add(sideComponent)
            }
        } ?: run {
            val text = "No Field Conditions".text().bold()
            displayList.add(text)
        }

        for ((i, component) in displayList.filter { it.string != "" }.withIndex()) {
            drawScaledText(
                context, font, component,
                textX, textY + i * lineHeight,
                1.0f, opacity, Int.MAX_VALUE, color, false, false, null, null
            )
        }

        context.disableScissor();
    }

    private fun setLegend(battleData: ConditionsData): MutableList<MutableComponent> {
        val legendList = mutableListOf<MutableComponent>()
        var sideMap = mutableMapOf<String, String>()
        for (sideData in battleData.sideList) {
            if (sideData.effect == "legend") {
                if (isActor == true) {
                    if (Minecraft.getInstance().player?.name?.string == sideData.playerName) {
                        sideMap["1"] = sideData.playerName
                    } else {
                        sideMap["2"] = sideData.playerName
                    }
                } else {
                    sideMap[sideData.side] = sideData.playerName
                }
            }
        }

        legendList.add("⬤ ${sideMap["1"]?.toPossessive()} Side".text().withRgb(0x227ace).bold())
        legendList.add("⬤ ${sideMap["2"]?.toPossessive()} Side".text().withRgb(0xbe2f2f).bold())

        return legendList
    }

    private fun resolveFieldTurns(condition: String, turnCounter: Int): MutableComponent {
        var fieldComponent = ""
        if (condition == "Unknown" || condition == "") {

        } else if (condition.contains("Terrain")) {
            if (turnCounter < 5) {
                fieldComponent = "$condition (${5 - turnCounter} or ${8 - turnCounter} turns)"
            } else {
                fieldComponent = "$condition (${8 - turnCounter} turns)"
            }
        } else if (condition.contains("Room") || condition == "Gravity") {
            fieldComponent = "$condition (${5 - turnCounter} turns)"
        }
        return fieldComponent.text().bold()
    }

    private fun resolveSideTurns(sideData: BattleSideData): MutableComponent {
        var sideComponent: String
        val turnCounter = sideData.turnCounter

        if (sideData.effect == "legend") {
            return "".text()
        }

        if (sideData.effect == "Reflect" || sideData.effect == "Light Screen" || sideData.effect == "Aurora Veil") {
            if (turnCounter < 5) {
                sideComponent = "${sideData.effect} (${5 - turnCounter} or ${8 - turnCounter} turns)"
            } else {
                sideComponent = "${sideData.effect} (${8 - turnCounter} turns)"
            }
        } else if (sideData.effect == "Tailwind") {
            sideComponent = "${sideData.effect} (${4 - turnCounter} turns)"
        } else {
            sideComponent = "${sideData.effect} (${5 - turnCounter} turns)"
        }

        return sideComponent.text().colorSort(sideData).bold()
    }

    private fun resolveHazards(sideData: BattleSideData): MutableComponent {
        val hazardComponent: String

        val layers: String = if (sideData.layers == 1) "layer" else "layers"
        if (sideData.effect.contains("Spikes")) {
            hazardComponent = "${sideData.effect} (${sideData.layers} $layers)"
        } else {
            hazardComponent = sideData.effect
        }

        return hazardComponent.text().colorSort(sideData).bold()
    }

    private fun resolveWeatherTurns(weatherTracker: WeatherTracker): MutableComponent {
        val weather = weatherTracker.weather
        val turnCounter = weatherTracker.turns
        val upkeep = weatherTracker.upkeep
        val disabled = weatherTracker.disabled

        if (weather == "" || weather == "none") {
            return "".text()
        }

        var weatherComponent: MutableComponent
        val oras = setOf("Delta Stream", "Desolate Land", "Primordial Sea")

        if (oras.contains(weather)) {
            weatherComponent = weather.text()
        } else if (upkeep && turnCounter < 5) {
            weatherComponent = "$weather (${5 - turnCounter} or ${8 - turnCounter} turns)".text()
        } else if (upkeep && turnCounter >= 5) {
            weatherComponent = "$weather (${8 - turnCounter} turns)".text()
        } else {
            weatherComponent = "$weather (${5 - turnCounter} or ${8 - turnCounter} turns)".text()
        }

        if (disabled) weatherComponent.strikethrough()

        return weatherComponent.bold()
    }
}