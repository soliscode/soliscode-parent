# Configuration reference

<!-- GUIDANCE: REFERENCE. Complete, accurate and short. No tutorials or opinions.
     - Document EVERY setting, each in the same structure.
     - For a library, the settings are usually builder methods, constructor arguments, system properties
       or a configuration file. Keep the sources that apply and delete the others.
     - Where a setting is a method, link to its Javadoc rather than repeating it. -->

## Configuration sources

{{PROJECT_NAME}} reads its configuration from these sources. Where a setting is given in more than one, the first in this list wins:

1. {{SOURCE}} <!-- GUIDANCE: for example "Values set in code, through the builder" -->
2. System properties, named `{{PROPERTY_PREFIX}}.<name>`
3. {{SOURCE}}
4. The defaults below

<!-- OPTIONAL: delete if the library reads no configuration file -->
## Configuration file format

```{{CONFIG_FORMAT}}
{{EXAMPLE_CONFIG_FILE}}
```

## Settings

<!-- GUIDANCE: Group by area. One table row for each setting, or a subsection each where one needs a longer description. -->

### {{SECTION_NAME}}

| Setting | System property | Type | Default | Description |
|---|---|---|---|---|
| `{{SETTING}}` | `{{PROPERTY_PREFIX}}.{{NAME}}` | `{{TYPE}}` | `{{DEFAULT}}` | {{DESCRIPTION}} |
| `{{SETTING}}` | `{{PROPERTY_PREFIX}}.{{NAME}}` | `{{TYPE}}` | `{{DEFAULT}}` | {{DESCRIPTION}} |

<!-- OPTIONAL: an expanded entry for a setting that needs more detail -->
#### `{{SETTING}}`

- **Type:** `{{TYPE}}`
- **Default:** `{{DEFAULT}}`
- **Allowed values:** {{VALUES_OR_RANGE}}
- **Since:** {{SINCE_VERSION}}
- **Deprecated:** {{DEPRECATION_NOTE}} <!-- OPTIONAL -->

{{DESCRIPTION}}

```java
{{EXAMPLE}}
```

## See also

- [How to {{TASK}}](../how-to/{{FILE}}.md)
- [API reference](api.md)
