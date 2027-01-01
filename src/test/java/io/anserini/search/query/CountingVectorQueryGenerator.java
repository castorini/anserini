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

package io.anserini.search.query;

import com.fasterxml.jackson.core.JsonProcessingException;
import org.apache.lucene.search.KnnFloatVectorQuery;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Query generator for tests that counts how many query strings are parsed.
 */
public class CountingVectorQueryGenerator extends VectorQueryGenerator {
  public static final AtomicInteger PARSED = new AtomicInteger();

  @Override
  public KnnFloatVectorQuery buildQuery(String field, String queryString, Integer topK) throws JsonProcessingException {
    PARSED.incrementAndGet();
    return super.buildQuery(field, queryString, topK);
  }
}
