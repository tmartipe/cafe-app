package mana.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Habilita los listeners asíncronos de eventos de dominio ({@code @ApplicationModuleListener}): corren
 * después del commit, en otro hilo y en su propia transacción, así un email lento no frena el registro.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
class AsyncConfig {}
