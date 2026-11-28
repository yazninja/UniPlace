# AI usage log

One entry per meaningful use.

| Date | Member | Tool and model | Purpose | Prompt summary | Kept | Modified (how) | Rejected (why) |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 2026-11-28 | `Yaz (yazninja)` | OpenCode (Big Pickle) | Get oriented in the repo and check how to run the commands | "How do I run the tests in this project?" / "Give me a sample JUnit test case for the Engine API" | The run commands and a JUnit skeleton to start from; the layout of `docs/`, `tests/` and `engine/openapi.yaml` | Read the contract and wrote the three cases and their Javadoc myself; fixed ENG-05 from 18/1 match to 35/2 matches; recorded the observed Engine responses instead of weakening assertions | WireMock-style mocked Engine tests (they would not test the vendor service); upgrading Spring Boot (it changes the system under test) |
| 2026-11-28 | `Yaz (yazninja)` | OpenCode (Big Pickle) | Work out the local JDK 26 build problem without disturbing the recommended JDK 17 setup | "Why do I need a Byte Buddy version?" / "Can I update the versions instead?" | The idea of changing only the JaCoCo, Mockito and Byte Buddy version properties in `portal/pom.xml` | Left `java.version` at 17 and Spring Boot at 3.3.5; JDK 17 stays the recommended environment, and the version bumps are only local JDK 26 compatibility | Skipping JaCoCo with `-Djacoco.skip=true` (hides coverage); treating the two failing API assertions as build errors |

## Reflection

AI was used as a quick way to understand the project layout, check the run commands and troubleshoot a local
build issue. It was not treated as the source of truth: expected values came from `engine/openapi.yaml` and
observed values were reproduced with `curl.exe` against the running Engine, which is how the ENG-05 mistake
was caught. JDK 17 remains the recommended setup; the `pom.xml` change only removes a JDK 26 tooling blocker
without changing the application, the compile target or the framework version.
