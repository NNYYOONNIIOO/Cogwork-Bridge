package com.cogwork.cogworkbridge.content.fluids;

import java.util.Objects;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import javax.annotation.Nullable;

/** A read-only preview using the same container rules as the item drain. */
public final class ItemDrainRecipes {
    public static final class Result {
        private final ItemStack container;
        private final FluidStack fluid;

        public Result(ItemStack container, FluidStack fluid) {
            this.container = container;
            this.fluid = fluid;
        }

        public ItemStack container() { return container; }
        public FluidStack fluid() { return fluid; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Result)) return false;
            Result other = (Result) obj;
            return Objects.equals(container, other.container)
                    && Objects.equals(fluid, other.fluid);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(container);
            return 31 * result + Objects.hashCode(fluid);
        }

        @Override
        public String toString() {
            return "Result[container=" + container + ", fluid=" + fluid + "]";
        }
    }
    private ItemDrainRecipes() { }
    @Nullable public static Result preview(ItemStack input) {
        return DrainProcessingRecipes.preview(input);
    }
}
