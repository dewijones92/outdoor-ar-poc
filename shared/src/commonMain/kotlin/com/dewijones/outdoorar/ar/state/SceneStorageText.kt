package com.dewijones.outdoorar.ar.state

object SceneStorageText {
    const val NOT_SAVED =
        "Not saved yet: this browser refused to store the change. It keeps trying; free up storage space " +
            "if this message stays."
    const val CHANGED_ELSEWHERE =
        "This scene was changed in another tab, so it was closed here. Open it again to see the latest version."
    const val DELETED_ELSEWHERE = "This scene was deleted in another tab, so it was closed here."
    const val START_FAILED =
        "The AR view couldn't start. Try Start again; if it keeps failing, check that this browser lets the " +
            "site store data."
}
