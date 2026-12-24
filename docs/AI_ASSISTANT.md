# Meridian Assistant

The chat button appears on every page. It explains how to use the application. It cannot read patient records, book visits or take payments.

## Settings

| Variable | Groq (hosted site) | Ollama (default, no key) |
|---|---|---|
| `MERIDIAN_AI_PROVIDER` | `openai` | `ollama` |
| `MERIDIAN_AI_ENDPOINT` | `https://api.groq.com/openai/v1/responses` | `http://127.0.0.1:11434/api/chat` |
| `MERIDIAN_AI_MODEL` | `openai/gpt-oss-20b` | `qwen3:1.7b` |
| `MERIDIAN_AI_LABEL` | `Groq` | leave empty |
| `OPENAI_API_KEY` | the Groq API key | not used |

`openai` means the OpenAI Responses format, which Groq also accepts. Set the variables in the terminal before `java -jar .\hospital-management-system.jar`, or in the host's environment settings. Never put a key in the code or in Git.

For Ollama, install it, run `ollama pull qwen3:1.7b`, and keep it running.

## Behaviour and limits

- Answers are based on `backend/src/main/resources/assistant-knowledge.txt`. Update that file when a workflow changes.
- Only the conversation, the guide and the user's role are sent to the provider. Do not type private medical details.
- At most 12 messages of context, 2,000 characters per message, and 12 requests per minute per address.
- The quick guides in the chat keep working when the provider is unavailable.
