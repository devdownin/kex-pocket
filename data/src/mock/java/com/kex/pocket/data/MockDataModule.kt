package com.kex.pocket.data

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class MockDataModule {
    @Binds @Singleton abstract fun bindSessionRepo(impl: MockKexBackendEngine): KexSessionRepository
    @Binds @Singleton abstract fun bindSupervisionRepo(impl: MockKexBackendEngine): SupervisionRepository
    @Binds @Singleton abstract fun bindKafkaRepo(impl: MockKafkaRepository): KafkaRepository
    @Binds @Singleton abstract fun bindIncidentRepo(impl: MockKexBackendEngine): IncidentRepository
    @Binds @Singleton abstract fun bindAgentRepo(impl: MockKexBackendEngine): AgentRepository
    @Binds @Singleton abstract fun bindInvestigationRepo(impl: MockKexBackendEngine): InvestigationRepository
    @Binds @Singleton abstract fun bindActionRepo(impl: MockKexBackendEngine): ActionRepository
    @Binds @Singleton abstract fun bindNotificationRepo(impl: MockKexBackendEngine): NotificationRepository
}
