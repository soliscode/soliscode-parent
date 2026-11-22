# Command-line reference

<!-- OPTIONAL: delete this page, and its line in ../README.md, if the library has no command-line interface.
     No SolisCode library has one today.
     GUIDANCE: If the command-line framework can print its help as Markdown, generate this page instead of
     writing it by hand. -->

## Synopsis

```text
{{CLI_NAME}} [global options] <command> [command options] [arguments]
```

## Global options

| Option | Short | Description | Default |
|---|---|---|---|
| `--help` | `-h` | Show help | |
| `--version` | | Print the version and exit | |
| `--config <path>` | `-c` | The configuration file | `{{CONFIG_FILE_PATH}}` |
| `--verbose` | `-v` | More output (may be repeated) | |

## Commands

### `{{CLI_NAME}} {{COMMAND}}`

{{ONE_LINE_DESCRIPTION}}

```text
{{CLI_NAME}} {{COMMAND}} [options] <{{ARG}}>
```

**Arguments**

| Argument | Required | Description |
|---|---|---|
| `<{{ARG}}>` | Yes | {{DESCRIPTION}} |

**Options**

| Option | Description | Default |
|---|---|---|
| `--{{FLAG}}` | {{DESCRIPTION}} | `{{DEFAULT}}` |

**Examples**

```sh
{{CLI_NAME}} {{COMMAND}} {{EXAMPLE_ARGS}}
```

## Exit codes

| Code | Meaning |
|---|---|
| `0` | Success |
| `1` | General error |
| `{{CODE}}` | {{MEANING}} |

## Environment variables

See [Configuration](configuration.md#configuration-sources).

## See also

- [Configuration](configuration.md)
- [Error messages](errors.md)
