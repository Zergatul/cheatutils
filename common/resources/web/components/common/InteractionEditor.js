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
            },
            // which actions module performs with this config: 'attack', 'use-item', 'break-block', 'interact-entity'
            actions: {
                type: Array,
                required: true
            }
        },
        setup(props, { emit }) {
            const { modelValue, actions } = toRefs(props);

            const hasAction = action => {
                return actions.value?.includes(action) ?? false;
            };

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
                hasAction,
                update,
            };
        }
    };

    components.add(args, 'SwitchCheckbox');
    components.add(args, 'Description');
    components.add(args, 'HotbarSlotSelector');

    return withCss(import.meta.url, args);
}