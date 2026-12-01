import * as FallbackLoader from '/fallback-loader.js'
import { withCss } from '/components/Loader.js'
import { components } from '/components.js'

const { computed, toRefs } = await FallbackLoader.vue();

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

            const isContinuous = computed(() => {
                const aimMode = modelValue.value?.aimMode;
                return aimMode == 'CONTINUOUS_SILENT' || aimMode == 'CONTINUOUS_VISIBLE';
            });

            const usesTicksOnTarget = computed(() => {
                return isContinuous.value || modelValue.value?.aimMode == 'MANUAL';
            });

            const update = () => {
                emit('update:modelValue', modelValue.value);
            };

            return {
                modelValue,
                isContinuous,
                usesTicksOnTarget,
                update,
            };
        }
    };

    components.add(args, 'SwitchCheckbox');
    components.add(args, 'Description');

    return withCss(import.meta.url, args);
}