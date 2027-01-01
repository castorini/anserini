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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.lucene.search.KnnFloatVectorQuery;
import org.kohsuke.args4j.CmdLineException;
import org.kohsuke.args4j.CmdLineParser;
import org.kohsuke.args4j.ParserProperties;

import io.anserini.encoder.dense.DenseEncoder;
import io.anserini.index.Constants;
import io.anserini.search.query.VectorQueryGenerator;
import io.anserini.search.topicreader.TopicReader;
import io.anserini.util.LoggingBootstrap;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SortedMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

/**
 * Main entry point for sharded HNSW dense vector search. Each query is encoded (or parsed) once, and the
 * prepared query is then used to search every shard. Queries are processed in batches to bound memory consumption.
 */
public final class SearchShardedHnswDenseVectors<K extends Comparable<K>> implements Runnable, Closeable {
  private static final Logger LOG = LogManager.getLogger(SearchShardedHnswDenseVectors.class);

  public static class Args extends SearchHnswDenseVectors.Args {
    // No additional arguments needed
  }

  // Number of queries whose prepared form and results are held in memory at a time.
  private static final int QUERY_BATCH_SIZE = 1024;

  private final Args args;
  private final int batchSize;
  private final List<HnswDenseSearcher<K>> searchers = new ArrayList<>();
  private final List<K> qids = new ArrayList<>();
  private final List<String> queries = new ArrayList<>();
  private final VectorQueryGenerator generator;
  private final DenseEncoder encoder;

  /*
   * Constructor for sharded HNSW dense vector search.
   * Any index names can be used as long as they are registered in IndexInfo.
   * The caller must provide comma-separated index paths:
   * e.g., "-index msmarco-v2.1-doc-segmented-shard00.arctic-embed-l.hnsw-int8,msmarco-v2.1-doc-segmented-shard01.arctic-embed-l.hnsw-int8"
   */
  public SearchShardedHnswDenseVectors(Args args) throws IOException {
    this(args, QUERY_BATCH_SIZE);
  }

  SearchShardedHnswDenseVectors(Args args, int batchSize) throws IOException {
    if (args.hits > args.efSearch) {
      throw new IllegalArgumentException(String.format(Locale.ROOT, "-hits must be less than or equal to -efSearch (hits=%d, efSearch=%d).", args.hits, args.efSearch));
    }

    this.args = args;
    this.batchSize = batchSize;

    // Parse comma-separated shard paths
    String[] shardPaths = args.index.split(",");

    LOG.info("============ Initializing {} ============", this.getClass().getSimpleName());
    LOG.info("Using {} shards: {}", shardPaths.length, args.index);
    LOG.info("Topics: {}", Arrays.toString(args.topics));
    LOG.info("Query generator: {}", args.queryGenerator);
    LOG.info("Encoder: {}", args.encoder);
    LOG.info("Threads per shard: {}", args.threads);

    DenseEncoder loadedEncoder = null;
    try {
      for (String shardPath : shardPaths) {
        // The encoder is intentionally left unset, since shards are searched with prepared queries.
        HnswDenseSearcher.Args shardArgs = new HnswDenseSearcher.Args();
        shardArgs.index = shardPath;
        shardArgs.queryGenerator = args.queryGenerator;
        shardArgs.efSearch = args.efSearch;
        shardArgs.threads = args.threads;

        searchers.add(new HnswDenseSearcher<>(shardArgs));
      }

      this.generator = HnswDenseSearcher.loadQueryGenerator(args.queryGenerator);
      loadedEncoder = args.encoder != null ? HnswDenseSearcher.loadEncoder(args.encoder) : null;

      SortedMap<K, Map<String, String>> topics = TopicReader.load(args.topics, args.topicReader);
      String topicField = args.topicField != null ? args.topicField : (args.encoder != null ? "title" : "vector");
      topics.forEach((qid, topic) -> {
        String query = topic.get(topicField);
        if (query == null) {
          throw new IllegalArgumentException(String.format("Unable to read topic field \"%s\".", topicField));
        }
        qids.add(qid);
        queries.add(query);
      });
    } catch (Exception e) {
      closeAll(loadedEncoder);
      throw e;
    }
    this.encoder = loadedEncoder;
  }

  @Override
  public void close() throws IOException {
    closeAll(encoder);
  }

  private void closeAll(DenseEncoder encoder) {
    LOG.info("Closing searchers...");
    for (HnswDenseSearcher<K> searcher : searchers) {
      try {
        searcher.close();
      } catch (IOException e) {
        LOG.warn("Error closing searcher", e);
      }
    }
    if (encoder != null) {
      encoder.close();
    }
    LOG.info("All searchers closed.");
  }

  @Override
  public void run() {
    LOG.info("============ Running Sharded Search ============");

    List<String> shardOutputPaths = IntStream.range(0, searchers.size())
        .mapToObj(i -> {
          String shardSuffix = ".shard" + String.format(Locale.ROOT, "%02d", i);
          if (args.output.endsWith(".txt")) {
            return args.output.substring(0, args.output.length() - ".txt".length()) + shardSuffix + ".txt";
          }
          return args.output + shardSuffix;
        })
        .toList();

    List<RunOutputWriter<K>> writers = new ArrayList<>();
    try {
      for (String shardOutputPath : shardOutputPaths) {
        writers.add(new RunOutputWriter<>(shardOutputPath, args.format, args.runtag, null));
      }

      for (int start = 0; start < queries.size(); start += batchSize) {
        int from = start;
        int to = Math.min(start + batchSize, queries.size());
        List<KnnFloatVectorQuery> prepared = prepareQueries(from, to);
        IntStream.range(0, searchers.size()).parallel()
            .forEach(i -> searchShard(searchers.get(i), writers.get(i), from, prepared));
        LOG.info("{} of {} queries processed", to, queries.size());
      }
    } catch (IOException e) {
      // Rethrow as unchecked; if we encounter an exception here, the caller should really look into it.
      throw new RuntimeException(e);
    } finally {
      for (RunOutputWriter<K> writer : writers) {
        try {
          writer.close();
        } catch (IOException e) {
          LOG.warn("Error closing shard output", e);
        }
      }
    }

    LOG.info("Concatenating shard results into {}", args.output);
    try {
      Files.createDirectories(Paths.get(args.output).getParent());
      Files.write(Paths.get(args.output), new byte[0]);

      boolean anyShardHasContent = false;
      for (String shardPath : shardOutputPaths) {
        Path path = Paths.get(shardPath);
        if (Files.exists(path) && Files.size(path) > 0) {
          anyShardHasContent = true;
          Files.write(Paths.get(args.output), Files.readAllBytes(path), StandardOpenOption.APPEND);
          LOG.info("Appended content from shard file: {} (size: {} bytes)", shardPath, Files.size(path));
        } else {
          LOG.warn("Shard file {} does not exist or is empty", shardPath);
        }
      }
      
      if (!anyShardHasContent) {
        LOG.warn("No shard files contained any content. Output file will be empty.");
      } else {
        LOG.info("All results concatenated successfully.");
      }
      
      LOG.info("Individual shard results are not deleted. Shard results for each shard are stored in the output directory as separate files.");
    } catch (IOException e) {
      throw new RuntimeException("Error concatenating shard results: " + e.getMessage(), e);
    }
  }

  // Encodes or parses queries [from, to). The result is null for a query that could not be prepared.
  private List<KnnFloatVectorQuery> prepareQueries(int from, int to) {
    List<Callable<KnnFloatVectorQuery>> tasks = new ArrayList<>(to - from);
    for (String query : queries.subList(from, to)) {
      tasks.add(() -> encoder != null ?
          new KnnFloatVectorQuery(Constants.VECTOR, encoder.encode(query), args.efSearch) :
          generator.buildQuery(Constants.VECTOR, query, args.efSearch));
    }
    return runTasks(tasks, from);
  }

  private void searchShard(HnswDenseSearcher<K> searcher, RunOutputWriter<K> writer, int from, List<KnnFloatVectorQuery> prepared) {
    List<Callable<ScoredDoc[]>> tasks = new ArrayList<>(prepared.size());
    for (int i = 0; i < prepared.size(); i++) {
      K qid = qids.get(from + i);
      KnnFloatVectorQuery query = prepared.get(i);
      tasks.add(() -> query != null ? searcher.search(qid, query, args.hits) : null);
    }

    List<ScoredDoc[]> results = runTasks(tasks, from);
    for (int i = 0; i < results.size(); i++) {
      if (results.get(i) != null) {
        writer.writeTopic(qids.get(from + i), queries.get(from + i), results.get(i));
      }
    }
  }

  // Runs one task per query, returning results in query order. As in HnswDenseSearcher#batch_search, a query that fails
  // does not stop the others; its result is null.
  private <T> List<T> runTasks(List<Callable<T>> tasks, int from) {
    List<T> results = new ArrayList<>(tasks.size());
    try (ExecutorService executor = Executors.newWorkStealingPool(args.threads)) {
      List<Future<T>> futures = executor.invokeAll(tasks);
      for (int i = 0; i < futures.size(); i++) {
        try {
          results.add(futures.get(i).get());
        } catch (ExecutionException e) {
          LOG.error("Error processing query {}", qids.get(from + i), e.getCause());
          results.add(null);
        }
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new RuntimeException("Interrupted while processing queries.", e);
    }
    return results;
  }

  public static void main(String[] args) throws Exception {
    LoggingBootstrap.installJulToSlf4jBridge();

    Args searchArgs = new Args();
    CmdLineParser parser = new CmdLineParser(searchArgs, ParserProperties.defaults().withUsageWidth(120));

    try {
      parser.parseArgument(args);
    } catch (CmdLineException e) {
      if (searchArgs.options) {
        System.err.printf("Options for %s:\n\n", SearchShardedHnswDenseVectors.class.getSimpleName());
        parser.printUsage(System.err);

        List<String> required = new ArrayList<>();
        parser.getOptions().forEach((option) -> {
          if (option.option.required()) {
            required.add(option.option.toString());
          }
        });
        System.err.printf("\nRequired options are %s\n", required);
        
        System.err.println("\nUsage example:");
        System.err.println("  -index \"msmarco-v2.1-doc-segmented-shard00.arctic-embed-l.hnsw-int8,msmarco-v2.1-doc-segmented-shard01.arctic-embed-l.hnsw-int8\"");
      } else {
        System.err.printf("Error: %s. For help, use \"-options\" to print out information about options.\n",
          e.getMessage());
      }

      return;
    }

    try (SearchShardedHnswDenseVectors<?> searcher = new SearchShardedHnswDenseVectors<>(searchArgs)) {
      searcher.run();
    } catch (RuntimeException e) {
      System.err.printf("Error: %s\n", e.getMessage());
    }
  }
}
