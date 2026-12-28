import { withCss } from '/components/Loader.js'
import { components } from '/components.js'

export function createComponent(template) {
    const args = {
        template,
        props: {
            config: { type: Object, required: true },
            line: { type: String, required: true }
        },
        emits: ['change'],
        computed: {
            isOutline() {
                return this.line === 'outline';
            }
        }
    };

    components.add(args, 'Description');
    return withCss(import.meta.url, args);
}