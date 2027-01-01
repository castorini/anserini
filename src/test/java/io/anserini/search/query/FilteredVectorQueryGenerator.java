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

import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.KnnFloatVectorQuery;
import org.apache.lucene.search.MatchAllDocsQuery;
import org.apache.lucene.search.TermQuery;

import io.anserini.index.Constants;

/**
 * Query generator for tests that excludes one document with a filter.
 */
public class FilteredVectorQueryGenerator extends VectorQueryGenerator {
  public static volatile String excludedDocid;

  @Override
  public KnnFloatVectorQuery buildQuery(String field, float[] vector, Integer topK) {
    return new KnnFloatVectorQuery(field, vector, topK, new BooleanQuery.Builder()
        .add(new MatchAllDocsQuery(), BooleanClause.Occur.MUST)
        .add(new TermQuery(new Term(Constants.ID, excludedDocid)), BooleanClause.Occur.MUST_NOT)
        .build());
  }
}
