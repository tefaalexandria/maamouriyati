package com.maamouriyati.app

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class AppFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun ComposeTestRule.type(index: Int, text: String) {
        onAllNodes(hasSetTextAction())[index].performScrollTo().performTextInput(text)
    }

    private fun ComposeTestRule.typeInDialog(index: Int, text: String) {
        onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog()))[index].performTextInput(text)
    }

    private fun ComposeTestRule.tapInDialog(text: String) {
        onNode(hasText(text) and hasAnyAncestor(isDialog())).performClick()
    }

    private fun ComposeTestRule.tap(text: String) {
        onAllNodesWithText(text)[0].performClick()
    }

    private fun ComposeTestRule.tapScroll(text: String) {
        onAllNodesWithText(text)[0].performScrollTo().performClick()
    }

    @Test
    fun full_flow_home_client_task_step_expense_and_back() {
        val c = compose
        c.waitForIdle()

        // 1) أول تشغيل: الرئيسية بتفتح
        c.onNodeWithText("مأمورياتي").assertExists()

        // 2) قائمة العملاء ← إضافة عميل من الـFAB
        c.tap("العملاء")
        c.waitForIdle()
        c.onNodeWithContentDescription("عميل جديد").performClick()
        c.waitForIdle()
        c.onNodeWithText("عميل جديد").assertExists()
        c.type(0, "أحمد توفيق")
        c.tapScroll("حفظ")
        c.waitForIdle()

        // 3) العميل ظهر في القائمة
        c.onNodeWithText("أحمد توفيق", substring = true).assertExists()

        // 4) تفاصيل العميل ← تاسك جديد
        c.onAllNodesWithText("أحمد توفيق", substring = true)[0].performClick()
        c.waitForIdle()
        c.onNodeWithText("بيانات العميل").assertExists()
        c.tapScroll("+ مهمة جديدة للعميل")
        c.waitForIdle()

        // 5) نموذج التاسك: خانة العنوان أول خانة
        c.type(0, "فتح ملف ضريبي")
        c.tapScroll("إنشاء المهمة")
        c.waitForIdle()
        c.onNodeWithText("فتح ملف ضريبي", substring = true).assertExists()
        c.onNodeWithText("بيانات المهمة").assertExists()

        // 6) إضافة خطوة من زرار الـFAB
        // ملاحظة موثّقة: الـFAB بيظهر في شجرة الـsemantics من غير Text ولا ContentDescription
        // (شوف تقرير الاختبار). بنضغطه بإحداثياته الحقيقية بدل النص.
        val fabNodes = c.onAllNodesWithText("خطوة").fetchSemanticsNodes()
        println("FAB_TEXT_NODES=" + fabNodes.size)
        c.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(56f, 426f)) }
        c.waitForIdle()
        c.type(0, "التوجه للمأمورية")
        c.tapScroll("إضافة الخطوة")
        c.waitForIdle()

        // 7) إضافة تكلفة على الخطوة
        c.tapScroll("+ إضافة تكلفة")
        c.waitForIdle()
        c.typeInDialog(0, "تاكسي")
        c.typeInDialog(1, "75.50")
        c.tapInDialog("حفظ")
        c.waitForIdle()
        c.onNodeWithText("مصروفات الخطوة: 75.50 ج.م", substring = true).assertExists()

        // 8) الرجوع بالزرار بتاع النظام يرجع لتفاصيل التاسك
        c.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        c.waitForIdle()
        c.onNodeWithText("بيانات المهمة").assertExists()

        // 9) والرجوع تاني يرجع لتفاصيل العميل
        c.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        c.waitForIdle()
        c.onNodeWithText("بيانات العميل").assertExists()

        // 10) والرجوع تالت يرجع لقائمة العملاء
        c.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        c.waitForIdle()
        c.onNodeWithText("أحمد توفيق", substring = true).assertExists()
        c.onNodeWithContentDescription("عميل جديد").assertExists()
    }
}
