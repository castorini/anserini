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

package io.anserini.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.After;
import org.junit.BeforeClass;
import org.junit.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.anserini.encoder.dense.CountingArcticEmbedLEncoder;
import io.anserini.search.query.CountingVectorQueryGenerator;
import io.anserini.search.query.FilteredVectorQueryGenerator;

/**
 * Tests for {@link SearchShardedHnswDenseVectors}
 */
public class SearchShardedHnswDenseVectorsTest {
  // Note, cannot extend StdOutStdErrRedirectableLuceneTestCase due to concurrency issues.
  // As a result, we cannot just call suppressJvmLogging() - must duplicate code below.
  private static final String SHARDED_RUN = "target/run-sharded-test";
  private static final String SHARDED_VECTORS_RUN = "target/run-sharded-vectors-test";
  private static final String INDEPENDENT_RUN = "target/run-sharded-independent-test";
  private static final String TOPICS = "target/topics-sharded-test.jsonl";
  private static final String[] SHARDS = {
      "src/test/resources/prebuilt_indexes/fake-index-shard00",
      "src/test/resources/prebuilt_indexes/fake-index-shard01"
  };

  @BeforeClass
  public static void setupClass() {
    java.util.logging.Logger root = java.util.logging.Logger.getLogger("");
    root.setLevel(java.util.logging.Level.OFF); // suppress INFO and below
    for (var handler : root.getHandlers()) {
      handler.setLevel(java.util.logging.Level.OFF);
    }

    Configurator.setLevel(SearchShardedHnswDenseVectorsTest.class.getName(), Level.ERROR);
    Configurator.setLevel(SearchShardedHnswDenseVectors.class.getName(), Level.ERROR);
    Configurator.setLevel(SearchHnswDenseVectors.class.getName(), Level.ERROR);
    Configurator.setLevel(HnswDenseSearcher.class.getName(), Level.ERROR);
  }

  @After
  public void tearDown() {
    deleteRunFiles(SHARDED_RUN);
    deleteRunFiles(SHARDED_VECTORS_RUN);
    new File(INDEPENDENT_RUN).delete();
    new File(TOPICS).delete();
  }

  @Test
  public void testBasicShardedSearch() throws Exception {
    // Verify the paths exist before running test
    String shardPath1 = "src/test/resources/prebuilt_indexes/fake-index-shard00";
    String shardPath2 = "src/test/resources/prebuilt_indexes/fake-index-shard01";

    assertTrue("Shard path 1 doesn't exist: " + shardPath1, Files.exists(Paths.get(shardPath1)));
    assertTrue("Shard path 2 doesn't exist: " + shardPath2, Files.exists(Paths.get(shardPath2)));

    // Verify topic file exists
    String topicFile = "src/test/resources/sample_topics/arctic.tsv";
    assertTrue("Topic file doesn't exist: " + topicFile, Files.exists(Paths.get(topicFile)));

    String runfile = SHARDED_RUN;
    deleteRunFiles(runfile);

    // Create parent directory for output if it doesn't exist
    Files.createDirectories(Paths.get(runfile).getParent());

    String[] searchArgs = new String[] {
        "-index", String.format("%s,%s", shardPath1, shardPath2),
        "-topics", topicFile,
        "-output", runfile,
        "-topicReader", "TsvString",
        "-topicField", "title",
        "-encoder", "ArcticEmbedL",
        "-threads", "1", // threadsPerShard
        "-efSearch", "100", // Reduced from 1000 to reduce memory usage
        "-hits", "10" }; // Reduced hit count to reduce memory usage

    SearchShardedHnswDenseVectors.main(searchArgs);

    assertRunFileExistsAndNonEmpty(runfile);
    assertRunFileExistsAndNonEmpty(runfile + ".shard00");
    assertRunFileExistsAndNonEmpty(runfile + ".shard01");
  }

  @Test
  public void testShardedSearchWithPreEncodedVectors() throws Exception {
    // Verify the paths exist before running test
    String shardPath1 = "src/test/resources/prebuilt_indexes/fake-index-shard00";
    String shardPath2 = "src/test/resources/prebuilt_indexes/fake-index-shard01";

    assertTrue("Shard path 1 doesn't exist: " + shardPath1, Files.exists(Paths.get(shardPath1)));
    assertTrue("Shard path 2 doesn't exist: " + shardPath2, Files.exists(Paths.get(shardPath2)));

    // Verify topic file exists
    String topicFile = "src/test/resources/sample_topics/arctic.jsonl";
    assertTrue("Topic file doesn't exist: " + topicFile, Files.exists(Paths.get(topicFile)));

    String runfile = SHARDED_VECTORS_RUN;
    deleteRunFiles(runfile);

    // Create parent directory for output if it doesn't exist
    Files.createDirectories(Paths.get(runfile).getParent());

    String[] searchArgs = new String[] {
        "-index", String.format("%s,%s", shardPath1, shardPath2),
        "-topics", topicFile,
        "-output", runfile,
        "-generator", "VectorQueryGenerator",
        "-topicReader", "JsonIntVector",
        "-topicField", "vector",
        "-threads", "1", // threadsPerShard
        "-efSearch", "100", // Reduced from 1000 to reduce memory usage
        "-hits", "10" }; // Reduced hit count to reduce memory usage

    SearchShardedHnswDenseVectors.main(searchArgs);

    assertRunFileExistsAndNonEmpty(runfile);
    assertRunFileExistsAndNonEmpty(runfile + ".shard00");
    assertRunFileExistsAndNonEmpty(runfile + ".shard01");
  }

  @Test
  public void testVectorsParsedOncePerQuery() throws Exception {
    SearchShardedHnswDenseVectors.Args args = vectorArgs(writeVectorTopics(5));
    args.queryGenerator = "CountingVectorQueryGenerator";

    CountingVectorQueryGenerator.PARSED.set(0);
    try (SearchShardedHnswDenseVectors<Integer> searcher = new SearchShardedHnswDenseVectors<>(args)) {
      searcher.run();
    }

    assertEquals(5, CountingVectorQueryGenerator.PARSED.get());
    assertMatchesIndependentShardSearches(args);
  }

  @Test
  public void testQueryGeneratorFilterIsPreserved() throws Exception {
    SearchShardedHnswDenseVectors.Args args = vectorArgs(writeVectorTopics(5));
    try (SearchShardedHnswDenseVectors<Integer> searcher = new SearchShardedHnswDenseVectors<>(args)) {
      searcher.run();
    }
    String docid = Files.readAllLines(Paths.get(args.output)).get(0).split(" ")[2];

    args.queryGenerator = "FilteredVectorQueryGenerator";
    FilteredVectorQueryGenerator.excludedDocid = docid;
    try (SearchShardedHnswDenseVectors<Integer> searcher = new SearchShardedHnswDenseVectors<>(args)) {
      searcher.run();
    }

    assertFalse(Files.readString(Paths.get(args.output)).contains(" " + docid + " "));
    assertMatchesIndependentShardSearches(args);
  }

  @Test
  public void testQueriesEncodedOnceWithSingleEncoder() throws Exception {
    SearchShardedHnswDenseVectors.Args args = baseArgs();
    args.topics = new String[] {"src/test/resources/sample_topics/arctic.tsv"};
    args.topicReader = "TsvString";
    args.encoder = "CountingArcticEmbedL";

    CountingArcticEmbedLEncoder.CREATED.set(0);
    CountingArcticEmbedLEncoder.CLOSED.set(0);
    CountingArcticEmbedLEncoder.ENCODED.set(0);
    try (SearchShardedHnswDenseVectors<String> searcher = new SearchShardedHnswDenseVectors<>(args)) {
      searcher.run();
    }

    assertEquals(1, CountingArcticEmbedLEncoder.CREATED.get());
    assertEquals(1, CountingArcticEmbedLEncoder.CLOSED.get());
    assertEquals(2, CountingArcticEmbedLEncoder.ENCODED.get());
    assertMatchesIndependentShardSearches(args);
  }

  @Test
  public void testResultsDoNotDependOnBatchSize() throws Exception {
    SearchShardedHnswDenseVectors.Args args = vectorArgs(writeVectorTopics(5));

    for (String format : new String[] {"trec", "msmarco"}) {
      args.format = format;
      for (int batchSize : new int[] {1, 2, 5, 6}) {
        try (SearchShardedHnswDenseVectors<Integer> searcher = new SearchShardedHnswDenseVectors<>(args, batchSize)) {
          searcher.run();
        }
        assertMatchesIndependentShardSearches(args);
      }
    }
  }

  @Test
  public void testMalformedVectorOnlySkipsThatQuery() throws Exception {
    Path topics = writeVectorTopics(3);
    Files.writeString(topics, "{\"qid\": 4, \"vector\": []}\n", StandardOpenOption.APPEND);
    SearchShardedHnswDenseVectors.Args args = vectorArgs(topics);

    Configurator.setLevel(SearchShardedHnswDenseVectors.class.getName(), Level.OFF);
    try (SearchShardedHnswDenseVectors<Integer> searcher = new SearchShardedHnswDenseVectors<>(args)) {
      searcher.run();
    } finally {
      Configurator.setLevel(SearchShardedHnswDenseVectors.class.getName(), Level.ERROR);
    }

    assertMatchesIndependentShardSearches(args);
  }

  private static SearchShardedHnswDenseVectors.Args baseArgs() {
    SearchShardedHnswDenseVectors.Args args = new SearchShardedHnswDenseVectors.Args();
    args.index = String.join(",", SHARDS);
    args.output = SHARDED_RUN;
    args.threads = 2;
    args.efSearch = 100;
    args.hits = 10;
    return args;
  }

  private static SearchShardedHnswDenseVectors.Args vectorArgs(Path topics) {
    SearchShardedHnswDenseVectors.Args args = baseArgs();
    args.topics = new String[] {topics.toString()};
    args.topicReader = "JsonIntVector";
    return args;
  }

  // Generates distinct queries by rotating the sample query vector. Query ids are in descending order in the file.
  private static Path writeVectorTopics(int n) throws Exception {
    ObjectMapper mapper = new ObjectMapper();
    List<Float> vector = new ArrayList<>();
    mapper.readTree(Paths.get("src/test/resources/sample_topics/arctic.jsonl").toFile())
        .get("vector").forEach(value -> vector.add(value.floatValue()));

    List<String> lines = new ArrayList<>();
    for (int i = n; i > 0; i--) {
      lines.add(String.format("{\"qid\": %d, \"vector\": %s}", i, mapper.writeValueAsString(vector)));
      Collections.rotate(vector, 7);
    }
    return Files.write(Paths.get(TOPICS), lines);
  }

  // Each shard run must be identical to searching that shard on its own, and the final run must be their concatenation.
  private static void assertMatchesIndependentShardSearches(SearchShardedHnswDenseVectors.Args args) throws Exception {
    StringBuilder concatenated = new StringBuilder();
    for (int i = 0; i < SHARDS.length; i++) {
      SearchHnswDenseVectors.Args shardArgs = new SearchHnswDenseVectors.Args();
      shardArgs.index = SHARDS[i];
      shardArgs.topics = args.topics;
      shardArgs.topicReader = args.topicReader;
      shardArgs.queryGenerator = args.queryGenerator;
      shardArgs.encoder = args.encoder;
      shardArgs.threads = args.threads;
      shardArgs.efSearch = args.efSearch;
      shardArgs.hits = args.hits;
      shardArgs.format = args.format;
      shardArgs.output = INDEPENDENT_RUN;
      try (SearchHnswDenseVectors<?> searcher = new SearchHnswDenseVectors<>(shardArgs)) {
        searcher.run();
      }

      String expected = Files.readString(Paths.get(INDEPENDENT_RUN));
      assertTrue(expected.length() > 0);
      assertEquals(expected, Files.readString(Paths.get(args.output + ".shard0" + i)));
      concatenated.append(expected);
    }
    assertEquals(concatenated.toString(), Files.readString(Paths.get(args.output)));
  }

  private static void assertRunFileExistsAndNonEmpty(String runfile) {
    File f = new File(runfile);
    assertTrue("Output file doesn't exist: " + runfile, f.exists());
    assertTrue("Output file is empty: " + runfile, f.length() > 0);
  }

  private static void deleteRunFiles(String runfile) {
    new File(runfile).delete();
    new File(runfile + ".shard00").delete();
    new File(runfile + ".shard01").delete();
  }
}
