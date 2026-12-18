# Evidence

Output captured from the running system, kept so every claim in DESIGN.md and the README can be
checked.

| File | What it shows | Captured |
| --- | --- | --- |
| `baseline-tests.txt` | The 12 given tests passing on the starter | 17 Dec, before any change |
| `baseline-api-docs.json` | The starter's OpenAPI description | 17 Dec, before any change |
| `final-api-docs.json` | The finished API's OpenAPI description | 18 Dec, after the feature |

`baseline-api-docs.json` is the server's one-line JSON laid out with two-space indents, so that a
later comparison shows any change to an existing endpoint line by line. Its content is unchanged.
`final-api-docs.json` is laid out the same way.

## The comparison (18 Dec 2026)

On the ten existing operations, the two descriptions differ only in documentation: the group
(`tags`), the one-line `summary` and the listed `responses`. Paths, methods, parameters, request
bodies, operation IDs and the starter's data shapes are identical. The baseline listed only "200"
for every existing operation; the final description lists the codes the code really returns
(DESIGN.md D10). Everything else is new: five paths, six data shapes, the title and the group
descriptions.
