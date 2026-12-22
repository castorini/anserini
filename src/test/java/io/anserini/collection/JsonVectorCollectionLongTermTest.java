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

package io.anserini.collection;

import static org.junit.Assert.assertEquals;

import java.util.Collections;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.lucene.analysis.core.WhitespaceAnalyzer;
import org.junit.Test;

import io.anserini.analysis.AnalyzerUtils;

public class JsonVectorCollectionLongTermTest {
  private static final ObjectMapper MAPPER = new ObjectMapper();

  private static List<String> index(String longTerm) {
    ObjectNode json = MAPPER.createObjectNode().put("id", "doc1").put("contents", "");
    json.putObject("vector").put(longTerm, 2).put("x", 3);

    return AnalyzerUtils.analyze(new WhitespaceAnalyzer(), new JsonVectorCollection.Document(json).contents());
  }

  @Test
  public void testLongestTermIsKept() {
    String term = "a".repeat(255);
    List<String> tokens = index(term);

    assertEquals(5, tokens.size());
    assertEquals(2, Collections.frequency(tokens, term));
    assertEquals(3, Collections.frequency(tokens, "x"));
  }

  @Test
  public void testTooLongTermDoesNotChangeOtherWeights() {
    List<String> tokens = index("a".repeat(255) + "x");

    assertEquals(List.of("x", "x", "x"), tokens);
  }
}
