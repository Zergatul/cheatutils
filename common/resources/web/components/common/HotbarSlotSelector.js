import * as FallbackLoader from '/fallback-loader.js'
import { withCss } from '/components/Loader.js'

const { computed, toRefs } = await FallbackLoader.vue();
let nextId = 1;

// Binds to array of selected hotbar slots, numbered 1-9
// Emits native "change" event from inner checkbox, so it can be used like <switch-checkbox>
export function createComponent(template) {
    const args = {
        template,
        props: {
            modelValue: {
                type: Array,
                required: true
            }
        },
        setup(props, { emit }) {
            const { modelValue } = toRefs(props);

            const isChecked = slot => {
                return modelValue.value?.includes(slot) ?? false;
            };

            const summary = computed(() => {
                const ranges = [];
                for (let slot = 1; slot <= 9; slot++) {
                    if (isChecked(slot)) {
                        const start = slot;
                        while (slot < 9 && isChecked(slot + 1)) {
                            slot++;
                        }
                        ranges.push(start === slot ? String(start) : `${start}..${slot}`);
                    }
                }
                return ranges.join(', ') || 'None';
            });

            const onChange = (slot, event) => {
                const slots = (modelValue.value ?? []).filter(s => s != slot);
                if (event.target.checked) {
                    slots.push(slot);
                    slots.sort((a, b) => a - b);
                }
                emit('update:modelValue', slots);
            };

            return {
                popoverId: 'hotbar-slots-' + nextId++,
                summary,
                isChecked,
                onChange
            };
        }
    };

    return withCss(import.meta.url, args);
}