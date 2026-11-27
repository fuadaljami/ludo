package ludo.sim

import ludo.engine.EngineInfo
import org.junit.Assert.assertTrue
import org.junit.Test

class SimScaffoldTest {
  @Test
  fun simDependsOnEngine() {
    assertTrue(EngineInfo.VERSION.isNotBlank())
  }
}
