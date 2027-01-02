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

package io.anserini.rerank.lib;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.core.WhitespaceAnalyzer;
import org.apache.lucene.document.BinaryDocValuesField;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.FieldType;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.MatchAllDocsQuery;
import org.apache.lucene.store.Directory;
import org.apache.lucene.tests.util.LuceneTestCase;
import org.apache.lucene.util.BytesRef;
import org.junit.Test;

import io.anserini.index.Constants;
import io.anserini.rerank.RerankerContext;
import io.anserini.search.ScoredDocs;
import io.anserini.search.SearchCollection;

/**
 * Tests for Rocchio with true relevance feedback ({@code -rf.qrels}), where the feedback documents are all of the
 * judged documents for a query and each score is the relevance grade.
 */
public class RocchioRerankerTest extends LuceneTestCase {
  private static final float BETA = 0.75f;
  private static final float GAMMA = 0.15f;
  private static final float ONE_OVER_SQRT_TWO = (float) (1.0 / Math.sqrt(2.0));

  private static void addDocument(IndexWriter writer, String docid, String contents) throws IOException {
    Document document = new Document();
    document.add(new StringField(Constants.ID, docid, Field.Store.YES));
    document.add(new BinaryDocValuesField(Constants.ID, new BytesRef(docid)));
    FieldType fieldType = new FieldType(TextField.TYPE_NOT_STORED);
    fieldType.setStoreTermVectors(true);
    document.add(new Field(Constants.CONTENTS, contents, fieldType));
    writer.addDocument(document);
  }

  private static Map<String, Float> expand(Map<String, Integer> judgments, int topFbDocs, boolean useNegative)
      throws IOException {
    return expand(judgments, true, topFbDocs, 10, useNegative);
  }

  private static Map<String, Float> expand(Map<String, Integer> judgments, boolean useRf, int topFbDocs,
      int bottomFbDocs, boolean useNegative) throws IOException {
    try (Directory directory = newDirectory(); Analyzer analyzer = new WhitespaceAnalyzer()) {
      try (IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig(analyzer))) {
        addDocument(writer, "relevant1", "good shared");
        addDocument(writer, "relevant2", "fine shared");
        addDocument(writer, "nonrelevant", "junk shared");
        // Filler keeps the terms above under the document frequency cutoff used for feedback terms.
        for (int i = 0; i < 40; i++) {
          addDocument(writer, "filler" + i, "filler");
        }
      }

      try (IndexReader reader = DirectoryReader.open(directory)) {
        SearchCollection.Args args = new SearchCollection.Args();
        args.rf_qrels = useRf ? "unused" : null;

        RerankerContext<String> context = new RerankerContext<>(new IndexSearcher(reader), "1",
            MatchAllDocsQuery.INSTANCE, null, "query", List.of("query"), null, args);
        new RocchioReranker<String>(analyzer, null, Constants.CONTENTS, 10, topFbDocs, 10, bottomFbDocs,
            1.0f, BETA, useNegative ? GAMMA : 0.0f, false, useNegative)
            .rerank(ScoredDocs.fromQrels(judgments, reader), context);

        return context.feedbackTerms;
      }
    }
  }

  @Test
  public void testNonRelevantJudgmentsAreNotPositiveFeedback() throws IOException {
    Map<String, Integer> judgments = new LinkedHashMap<>();
    judgments.put("relevant1", 1);
    judgments.put("nonrelevant", 0);

    Map<String, Float> terms = expand(judgments, 10, false);

    assertFalse(terms.containsKey("junk"));
    assertEquals(BETA * ONE_OVER_SQRT_TWO, terms.get("good"), 1e-6f);
    assertEquals(BETA * ONE_OVER_SQRT_TWO, terms.get("shared"), 1e-6f);
  }

  @Test
  public void testAllRelevantJudgmentsAreUsed() throws IOException {
    Map<String, Integer> judgments = new LinkedHashMap<>();
    judgments.put("relevant1", 1);
    judgments.put("relevant2", 2);

    // topFbDocs applies to pseudo-relevance feedback only; judged documents have no rank to cut off.
    Map<String, Float> terms = expand(judgments, 1, false);

    assertTrue(terms.containsKey("good"));
    assertTrue(terms.containsKey("fine"));
  }

  @Test
  public void testNegativeFeedbackUsesNonRelevantJudgmentsOnly() throws IOException {
    Map<String, Integer> judgments = new LinkedHashMap<>();
    judgments.put("relevant1", 1);
    judgments.put("nonrelevant", 0);

    Map<String, Float> terms = expand(judgments, 10, true);

    // "good" occurs only in the relevant document, so negative feedback must not lower its weight.
    assertEquals(BETA * ONE_OVER_SQRT_TWO, terms.get("good"), 1e-6f);
    assertEquals((BETA - GAMMA) * ONE_OVER_SQRT_TWO, terms.get("shared"), 1e-6f);
    assertFalse(terms.containsKey("junk"));
  }

  @Test
  public void testPseudoRelevanceFeedbackUsesBothEndsOfTheRankedList() throws IOException {
    // Without -rf.qrels the documents are a ranked list and the scores are not used to select them.
    Map<String, Integer> ranked = new LinkedHashMap<>();
    ranked.put("relevant1", 3);
    ranked.put("relevant2", 2);
    ranked.put("nonrelevant", 1);

    Map<String, Float> terms = expand(ranked, false, 1, 1, true);

    // Top document is positive feedback, bottom document is negative feedback, the middle one is ignored.
    assertEquals(BETA * ONE_OVER_SQRT_TWO, terms.get("good"), 1e-6f);
    assertEquals((BETA - GAMMA) * ONE_OVER_SQRT_TWO, terms.get("shared"), 1e-6f);
    assertFalse(terms.containsKey("fine"));
    assertFalse(terms.containsKey("junk"));
  }
}
