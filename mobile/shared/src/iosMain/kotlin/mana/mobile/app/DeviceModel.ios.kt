package mana.mobile.app

import platform.UIKit.UIDevice

actual fun deviceModel(): String? = UIDevice.currentDevice.model.take(100).ifBlank { null }
