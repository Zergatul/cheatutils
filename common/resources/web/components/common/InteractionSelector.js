import * as FallbackLoader from '/fallback-loader.js'
import { components } from '/components.js'

const { toRefs } = await FallbackLoader.vue();

export function createComponent(template) {
    const args = {
        template: template,
        props: {
            modelValue: {
                required: true
            }
        },
        setup(props, { emit }) {
            const { modelValue } = toRefs(props);

            const update = () => {
                emit('update:modelValue', modelValue.value);
            };

            return {
                modelValue,
                update,
            };
        }
    };
    components.add(args, 'SwitchCheckbox');
    components.add(args, 'Description');
    return args;
}