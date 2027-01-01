/*
 * Anserini: A Lucene toolkit for reproducible information retrieval research
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.anserini.encoder.dense;

import ai.onnxruntime.OrtException;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.URISyntaxException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Encoder for tests that counts how many encoders are created and closed, and how many queries are encoded.
 */
public class CountingArcticEmbedLEncoder extends ArcticEmbedLEncoder {
  public static final AtomicInteger CREATED = new AtomicInteger();
  public static final AtomicInteger CLOSED = new AtomicInteger();
  public static final AtomicInteger ENCODED = new AtomicInteger();

  public CountingArcticEmbedLEncoder() throws IOException, OrtException, URISyntaxException {
    super();
    CREATED.incrementAndGet();
  }

  @Override
  public float[] encode(@NotNull String query) throws OrtException {
    ENCODED.incrementAndGet();
    return super.encode(query);
  }

  @Override
  public void close() {
    CLOSED.incrementAndGet();
    super.close();
  }
}
