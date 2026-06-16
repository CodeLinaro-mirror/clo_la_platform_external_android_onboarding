package com.android.onboarding.datastore.testing

import android.os.PersistableBundle
import com.android.onboarding.datastore.OnboardingDataStore
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.PersistableSerializer
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.test.TestScope

/** A fake implementation of [OnboardingDataStore] that stores data in memory. */
class FakeOnboardingDataStore(private val coroutineScope: CoroutineScope = TestScope()) :
  OnboardingDataStore {

  private val data = ConcurrentHashMap<String, PersistableBundle>()

  override suspend fun <T> write(key: String, value: T, serializer: PersistableSerializer<T>) {
    data[key] = serializer.toPersistableBundle(value)
  }

  override suspend fun <T : Persistable> write(key: String, value: T) =
    write(key, value, Persistable::toPersistableBundle)

  override fun <T> writeAsync(
    key: String,
    value: T,
    serializer: PersistableSerializer<T>,
  ): ListenableFuture<Unit> = coroutineScope.future { write(key, value, serializer) }

  override fun <T : Persistable> writeAsync(key: String, value: T): ListenableFuture<Unit> =
    writeAsync(key, value, Persistable::toPersistableBundle)

  override fun <T> writeBlocking(key: String, value: T, serializer: PersistableSerializer<T>) {
    data[key] = serializer.toPersistableBundle(value)
  }

  override fun <T : Persistable> writeBlocking(key: String, value: T) {
    data[key] = Persistable.toPersistableBundle(value)
  }

  override suspend fun <T> read(key: String, deserializer: PersistableDeserializer<T>): T? =
    data[key]?.let { deserializer.fromPersistableBundle(it) }

  override fun <T> readAsync(
    key: String,
    deserializer: PersistableDeserializer<T>,
  ): ListenableFuture<T?> = coroutineScope.future { read(key, deserializer) }

  override fun <T> readBlocking(key: String, deserializer: PersistableDeserializer<T>): T? =
    data[key]?.let { deserializer.fromPersistableBundle(it) }
}
