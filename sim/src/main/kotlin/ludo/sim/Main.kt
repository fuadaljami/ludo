package ludo.sim

import ludo.engine.EngineInfo

fun main(args: Array<String>) {
  println("Ludo simulation harness (engine ${EngineInfo.VERSION}), args=${args.joinToString(" ")}")
}
