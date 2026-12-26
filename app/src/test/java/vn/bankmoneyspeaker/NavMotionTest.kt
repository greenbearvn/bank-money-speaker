package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.bankmoneyspeaker.ui.common.NavMotion
import vn.bankmoneyspeaker.ui.common.NavMotion.Kind

class NavMotionTest {
    @Test fun kinds() {
        assertEquals(Kind.TAB_FORWARD, NavMotion.kind(0, 3))   // Trang chủ → Bán hàng: slides in from the right
        assertEquals(Kind.TAB_BACKWARD, NavMotion.kind(5, 1))  // Cài đặt → Lịch sử: from the left
        assertEquals(Kind.PUSH, NavMotion.kind(3, 3))          // Bán hàng → a POS sub-screen
        assertEquals(Kind.PUSH, NavMotion.kind(null, 2))
        assertEquals(Kind.PUSH, NavMotion.kind(1, null))
    }
}
