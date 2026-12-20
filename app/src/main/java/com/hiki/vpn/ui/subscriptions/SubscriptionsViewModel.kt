package com.hiki.vpn.ui.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.domain.model.Subscription
import com.hiki.vpn.domain.repository.ServerRepository
import com.hiki.vpn.domain.repository.SubscriptionRepository
import com.hiki.vpn.ui.ViewModelFeedback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SubscriptionItem(
    val subscription: Subscription,
    val importedServers: List<ServerProfile>,
)

data class SubscriptionsUiState(
    val items: List<SubscriptionItem> = emptyList(),
    val feedback: ViewModelFeedback? = null,
)

class SubscriptionsViewModel(
    private val subscriptionRepository: SubscriptionRepository,
    serverRepository: ServerRepository,
) : ViewModel() {

    private val feedback = MutableStateFlow<ViewModelFeedback?>(null)

    val uiState: StateFlow<SubscriptionsUiState> = combine(
        subscriptionRepository.observeSubscriptions(),
        serverRepository.observeServers(),
        feedback,
    ) { subscriptions, servers, message ->
        SubscriptionsUiState(
            items = subscriptions.map { subscription ->
                SubscriptionItem(
                    subscription = subscription,
                    importedServers = servers.filter { it.subscriptionId == subscription.id },
                )
            },
            feedback = message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SubscriptionsUiState())

    fun addSubscription(name: String, url: String) {
        viewModelScope.launch {
            runCatching { subscriptionRepository.add(name, url) }
                .onSuccess {
                    feedback.value = ViewModelFeedback(
                        "Ссылка на подписку сохранена. Импорт серверов из подписок появится на этапе 3.",
                    )
                }
                .onFailure {
                    feedback.value = ViewModelFeedback(it.message ?: "Не удалось добавить подписку", true)
                }
        }
    }

    fun deleteSubscription(subscription: Subscription) {
        viewModelScope.launch {
            runCatching { subscriptionRepository.delete(subscription.id) }
                .onSuccess {
                    feedback.value = ViewModelFeedback("Подписка «${subscription.name}» удалена")
                }
                .onFailure {
                    feedback.value = ViewModelFeedback("Не удалось удалить подписку: ${it.message}", true)
                }
        }
    }

    /**
     * Честная заглушка: загрузка и разбор подписок не реализованы на этапе 1.
     * Никаких фиктивных «успешных обновлений» не выполняется.
     */
    fun refreshSubscription(subscription: Subscription) {
        feedback.value = ViewModelFeedback(
            "Обновление подписки «${subscription.name}» пока не реализовано: загрузка и импорт серверов запланированы на этап 3.",
        )
    }

    fun clearFeedback() {
        feedback.value = null
    }
}
