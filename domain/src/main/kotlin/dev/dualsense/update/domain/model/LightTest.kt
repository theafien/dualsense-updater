package dev.dualsense.update.domain.model

/** Teste que muda a cor da luz pela API pública do Android. Se a luz mudou, só a pessoa vê. */
sealed interface LightTest {
    data object Running : LightTest

    /** O Android não oferece a luz deste controle, por exemplo com o cabo USB em uso pelo app. */
    data object Unavailable : LightTest
    data object Sent : LightTest
}
