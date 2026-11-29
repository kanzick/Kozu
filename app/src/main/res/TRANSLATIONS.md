# UI translations

## Source

- `values/strings.xml` holds the complete English resource (default).
- Keep each locale in one `strings.xml`; do not create a second app-specific strings file.
- Every user-facing sentence lives in these files. Nothing visible to the user is written inline in Kotlin.

## Using strings in code

- Compose: `stringResource(R.string.key)` and `pluralStringResource(R.plurals.key, count, count)`.
- Anywhere else (ViewModels, repositories, services, enum labels): `AppStrings.get(R.string.key, args...)` and `AppStrings.plural(R.plurals.key, count, args...)`. It always follows the language currently chosen in Settings.
- Enum labels keep a `@param:StringRes` resource id and expose `label` as a getter, so they never freeze in the language that was active when the class loaded.
- Never store a translated string in a top-level `val` or `const val`. Use a function or a getter.
- Never compare translated text. Match on keys, enum names or exception types. `AppStrings.english(R.string.key)` returns the English text when a stable token is required (for example osu! search syntax).
- Terms that belong to osu! (osu!, taiko, catch, mania, Ranked, Loved, Graveyard, BPM, etc...) stay untranslated in every language.

## Adding a language

1. Create `values-xx/strings.xml` with every key from the English file. Keep placeholders identical and use the plural quantities required by the language.
2. Add one entry to `AppLanguage` (`domain/model/AppLanguage.kt`) with its language tag and a `language_xxx` label resource containing the language's own name.
3. Add the tag to `res/xml/locales_config.xml`.

No other code change is needed: language detection, the in-app picker and `AppStrings` all work from `AppLanguage`.
