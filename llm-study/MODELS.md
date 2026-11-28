# Models

The study uses the three language models that the KIT Scientific Computing Center (SCC) hosts
locally in its KI-Toolbox (https://www.scc.kit.edu/en/services/ki-toolbox.php). The information
below is taken from the documentation of the service as of 28 November 2026.

| Model | Model identifier | Developer | Alias in the KI-Toolbox | Intelligence index listed by the service |
| --- | --- | --- | --- | --- |
| Mistral Small 4 | `kit.mistral-small-4-119b-a8b` | Mistral AI (France) | `alias.simple-local` | 11.3 |
| DeepSeek V4 Flash | `kit.deepseek-v4-flash` | DeepSeek AI (China) | `alias.medium-local` | 34.4 |
| GLM-5.3 Flash | `kit.glm-5.3-flash` | Z.ai (China) | `alias.complex-local` | 41.8 |

Common properties:

- **Open-weight models, hosted on premises.** The models run exclusively at the SCC; prompts
  and replies do not leave KIT.
- **Serving.** The models are served with vLLM and LMCache on a Kubernetes cluster of four
  Dell XE7745 nodes with eight NVIDIA RTX PRO 6000 Blackwell GPUs each, behind LiteLLM and
  Open WebUI.
- **Access.** OpenAI-compatible API at `https://ki-toolbox.scc.kit.edu/api`; an API key is
  created in the KI-Toolbox under Settings, Accounts, API Key.
- **Cost.** The local models are free of charge for members of KIT.
- **Rate limits.** 60 requests per minute and 2,000 requests per day at the time of the study;
  the 120 requests of the study stay well below them.

The study addresses the models by their identifiers, not by the aliases, because the service
may redirect an alias to another model.

## Running the study with these models

```bash
export LLM_API_KEY=...        # API key of the KI-Toolbox; do not store it in this repository
python3 llm-study/run_study.py --base-url https://ki-toolbox.scc.kit.edu/api \
  --models kit.mistral-small-4-119b-a8b kit.deepseek-v4-flash kit.glm-5.3-flash --runs 10
python3 llm-study/score.py
python3 llm-study/make_paper_table.py
```
