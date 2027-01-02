export default {
  ignoreFiles: ['src/tokens.generated.css'],
  referenceFiles: ['src/tokens.generated.css'],
  rules: {
    'color-no-hex': true,
    'color-named': 'never',
    'function-disallowed-list': ['rgb', 'rgba', 'hsl', 'hsla', 'hwb', 'lab', 'lch', 'oklab', 'oklch', 'color'],
    'no-unknown-custom-properties': true,
    // Media queries cannot resolve CSS custom properties.
    'unit-disallowed-list': [['px', 'rem', 'em', 'pt'], { ignoreMediaFeatureNames: { px: ['max-width'] } }],
  },
}
