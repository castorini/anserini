# Anserini Dev Environment Installation for Users

You'll need Java 21 and Maven 3.9+ to build Anserini.
Clone our repo then build with `bin/build.sh`.
The script is just a wrapper around Maven:

```bash
mvn clean package
```

With that, you should be ready to go.

## GPU Query Encoding

ONNX encoders, including `ArcticEmbedLEncoder`, first attempt to initialize CUDA device 0.
If CUDA registration or session creation fails, they log the reason and create a CPU session.
The default build includes the CPU runtime and therefore falls back to CPU.

To build with the CUDA-enabled ONNX Runtime on Linux x64 or Windows x64:

```bash
mvn clean package -Donnxruntime.artifactId=onnxruntime_gpu
```

Install the CUDA and cuDNN versions compatible with ONNX Runtime 1.17.0; see the
[ONNX Runtime CUDA requirements](https://onnxruntime.ai/docs/execution-providers/CUDA-ExecutionProvider.html#requirements).
The GPU runtime replaces the CPU runtime dependency; do not include both artifacts on the classpath.
This accelerates model inference for query encoding; Lucene retrieval still runs on CPU.
Fallback applies during session initialization, not to failures during an encoding call.

<details>
<summary>Windows tips</summary>

If you are using Windows, please use WSL2 to build Anserini.
Please refer to the [WSL2 Installation](https://learn.microsoft.com/en-us/windows/wsl/install) document to install WSL2 if you haven't already.

Note that on Windows without WSL2, tests may fail due to encoding issues, see [#1466](https://github.com/castorini/anserini/issues/1466).
A simple workaround is to skip tests by adding `-Dmaven.test.skip=true` to the above `mvn` command.
See [#1121](https://github.com/castorini/pyserini/discussions/1121) for additional discussions on debugging Windows build errors.

</details>
