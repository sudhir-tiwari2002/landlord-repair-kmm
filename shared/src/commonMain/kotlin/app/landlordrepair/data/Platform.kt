package app.landlordrepair.data

import io.ktor.client.engine.HttpClientEngine

expect fun platformSettings(): AppSettings

expect fun platformEngine(): HttpClientEngine
