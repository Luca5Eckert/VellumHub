import tseslint from 'typescript-eslint'
import hooks from 'eslint-plugin-react-hooks'

export default tseslint.config(
  { ignores: ['dist/', 'storybook-static/', 'playwright-report/', 'test-results/'] },
  ...tseslint.configs.recommended,
  {
    files: ['src/**/*.tsx'],
    plugins: { 'react-hooks': hooks },
    rules: {
      'no-restricted-syntax': [
        'error',
        {
          selector: 'JSXAttribute[name.name="style"]',
          message: 'Use a CSS class with design tokens so Stylelint can validate the declarations.',
        },
        {
          selector: 'JSXAttribute:is([name.name="fill"], [name.name="stroke"], [name.name="color"]) Literal:not([value="currentColor"]):not([value="none"])',
          message: 'Set the SVG color in CSS using a design token.',
        },
      ],
      'react-hooks/rules-of-hooks': 'error',
      'react-hooks/exhaustive-deps': 'error',
    },
  },
)
