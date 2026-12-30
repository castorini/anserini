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

package io.anserini.encoder;

import ai.djl.modality.nlp.DefaultVocabulary;
import ai.djl.modality.nlp.bert.BertFullTokenizer;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.providers.OrtCUDAProviderOptions;
import org.apache.commons.io.FileUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;

import io.anserini.util.CacheDirectoryResolver;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;

public abstract class OnnxEncoder<T> implements AutoCloseable {
  private static final Logger LOG = LogManager.getLogger(OnnxEncoder.class);

  private static final String BASE_CONFIG_NAME = "config.json";

  protected static final String CLS = "[CLS]";
  protected static final String SEP = "[SEP]";
  protected static final String PAD = "[PAD]";

  private final String modelName;
  private final String modelUrl;
  private final String vocabName;
  private final String vocabUrl;
  private final String configUrl;

  protected final BertFullTokenizer tokenizer;
  protected final DefaultVocabulary vocab;

  protected final OrtEnvironment environment;
  protected final OrtSession session;

  public OnnxEncoder(@NotNull String modelName, @NotNull String modelUrl, @NotNull String vocabName, @NotNull String vocabUrl, @NotNull String configUrl)
      throws IOException, OrtException, URISyntaxException {
    this(modelName, modelUrl, vocabName, vocabUrl, configUrl, true);
  }

  /** Allows subclasses to initialize a non-BERT tokenizer while retaining the existing asset-loading flow. */
  protected OnnxEncoder(@NotNull String modelName, @NotNull String modelUrl, @NotNull String vocabName,
                        @NotNull String vocabUrl, String configUrl, boolean useBertTokenizer)
      throws IOException, OrtException, URISyntaxException {
    this.vocabName = vocabName;
    this.vocabUrl = vocabUrl;
    this.modelName = modelName;
    this.modelUrl = modelUrl;
    this.configUrl = configUrl;

    if (useBertTokenizer) {
      this.vocab = DefaultVocabulary.builder()
          .addFromTextFile(getVocabPath())
          .optUnknownToken("[UNK]")
          .build();
      this.tokenizer = new BertFullTokenizer(vocab, true);
    } else {
      this.vocab = null;
      this.tokenizer = null;
    }

    this.environment = OrtEnvironment.getEnvironment();
    this.session = createSession(environment, getModelPath().toString());
  }

  /** Prefer CUDA device 0, falling back to a fresh CPU session if CUDA initialization fails. */
  static OrtSession createSession(OrtEnvironment environment, String modelPath) throws OrtException {
    try (OrtSession.SessionOptions options = new OrtSession.SessionOptions();
         OrtCUDAProviderOptions cudaOptions = new OrtCUDAProviderOptions(0)) {
      // Keep float32 inference close to CPU results rather than using reduced-precision TF32 math.
      cudaOptions.add("use_tf32", "0");
      options.addCUDA(cudaOptions);
      OrtSession session = environment.createSession(modelPath, options);
      LOG.info("ONNX encoder initialized with CUDA device 0 (TF32 disabled): {}", modelPath);
      return session;
    } catch (OrtException | UnsatisfiedLinkError e) {
      LOG.info("CUDA initialization failed; falling back to CPU: {}", e.getMessage());
    }

    try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
      return environment.createSession(modelPath, options);
    }
  }

  public OnnxEncoder(@NotNull String modelName, @NotNull String modelUrl, @NotNull String vocabName, @NotNull String vocabUrl) 
      throws IOException, OrtException, URISyntaxException{
    this(modelName, modelUrl, vocabName, vocabUrl, null);
  }

  public Path getVocabPath() throws URISyntaxException, IOException {
    File vocabFile = CacheDirectoryResolver.getEncodersCachePath().resolve(vocabName).toFile();
    if (!vocabFile.exists()) {
      FileUtils.copyURLToFile(new URI(vocabUrl).toURL(), vocabFile);
    }

    return vocabFile.toPath();
  }

  public Path getModelPath() throws IOException, URISyntaxException {
    Path cachePath = CacheDirectoryResolver.getEncodersCachePath();
    File modelFile = cachePath.resolve(modelName).toFile();
    if (!modelFile.exists()) {
      FileUtils.copyURLToFile(new URI(modelUrl).toURL(), modelFile);
    }
    // A previous config download can fail after the model has already been cached.
    if (configUrl != null) {
      File configFile = cachePath.resolve(this.getClass().getSimpleName() + '-' + BASE_CONFIG_NAME).toFile();
      if (!configFile.exists()) {
        FileUtils.copyURLToFile(new URI(configUrl).toURL(), configFile);
      }
    }

    return modelFile.toPath();
  }

  protected long[] convertTokensToIds(List<String> tokens, int maxLen) {
    int numTokens = Math.min(tokens.size(), maxLen);
    long[] tokenIds = new long[numTokens];
    for (int i = 0; i < numTokens; i++) {
      tokenIds[i] = vocab.getIndex(tokens.get(i));
    }
    if (numTokens > 1) {
      tokenIds[numTokens - 1] = vocab.getIndex(SEP);
    }
    return tokenIds;
  }

  protected long[] convertTokensToIds(List<String> tokens) {
    return convertTokensToIds(tokens, Integer.MAX_VALUE);
  }

  public abstract T encode(@NotNull String query) throws OrtException;

  public void close() {
    try {
      this.session.close();
      // Note that we don't need to close the environment: according to docs, it's a no-op.
    } catch (OrtException e) {
      // Nothing we can do at this point, so log and move on.
      LOG.error("Error closing session: {}", e.getMessage());
    }
  }
}
