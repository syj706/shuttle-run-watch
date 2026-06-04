package com.fireengineer.shuttlerun.phone

import kotlinx.coroutines.flow.MutableStateFlow

// WHY(v2.2.6): LiveData → StateFlow.
// LiveData.postValue는 메인 스레드로 dispatch 후 notifyObservers — 불필요한 박싱.
// StateFlow는 아무 스레드에서 .value = x 로 즉시 방출 → Compose collectAsState()와
// 정합이 좋아 불필요한 recomposition을 제거하고 Compose 스냅샷 시스템과 통합됨.
object AudioStateHolder {
    val isPlaying = MutableStateFlow(false)
    val positionMs = MutableStateFlow(0)
    val lastSavedFile = MutableStateFlow("")
    val settingsSynced = MutableStateFlow(false)
}
