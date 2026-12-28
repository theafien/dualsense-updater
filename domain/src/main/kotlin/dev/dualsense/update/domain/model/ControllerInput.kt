package dev.dualsense.update.domain.model

enum class ControllerButton(val label: String) {
    CREATE("Criar"), L3("L3"), R3("R3"), OPTIONS("Opções"),
    UP("Cima"), RIGHT("Direita"), DOWN("Baixo"), LEFT("Esquerda"),
    L2("L2"), R2("R2"), L1("L1"), R1("R1"),
    TRIANGLE("Triângulo"), CIRCLE("Círculo"), CROSS("Cruz"), SQUARE("Quadrado"),
    PS("PS"), TOUCHPAD("Touchpad"), MUTE("Mudo"),
}

/** Eixos de -1 a 1 (positivo = direita e baixo) e gatilhos de 0 a 1. */
data class ControllerInput(
    val leftX: Float = 0f,
    val leftY: Float = 0f,
    val rightX: Float = 0f,
    val rightY: Float = 0f,
    val leftTrigger: Float = 0f,
    val rightTrigger: Float = 0f,
    val buttons: Set<ControllerButton> = emptySet(),
)
