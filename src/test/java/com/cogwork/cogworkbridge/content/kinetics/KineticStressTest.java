package com.cogwork.cogworkbridge.content.kinetics;

import com.cogwork.cogworkbridge.content.contraptions.bearing.ClockworkBearingTileEntity;
import com.cogwork.cogworkbridge.content.contraptions.bearing.MechanicalBearingTileEntity;
import com.cogwork.cogworkbridge.content.contraptions.bearing.WindmillBearingTileEntity;
import com.cogwork.cogworkbridge.content.contraptions.elevator.ElevatorPulleyTileEntity;
import com.cogwork.cogworkbridge.content.contraptions.gantry.GantryCarriageTileEntity;
import com.cogwork.cogworkbridge.content.contraptions.gantry.GantryShaftTileEntity;
import com.cogwork.cogworkbridge.content.contraptions.piston.MechanicalPistonTileEntity;
import com.cogwork.cogworkbridge.content.contraptions.pulley.RopePulleyTileEntity;
import com.cogwork.cogworkbridge.content.display.DisplayBoardTileEntity;
import com.cogwork.cogworkbridge.content.equipment.BacktankTileEntity;
import com.cogwork.cogworkbridge.content.fluids.FluidValveTileEntity;
import com.cogwork.cogworkbridge.content.fluids.HosePulleyTileEntity;
import com.cogwork.cogworkbridge.content.fluids.MechanicalPumpTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.chain.ChainDriveTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.chainconveyor.ChainConveyorTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.clock.CuckooClockTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.cogwheel.CogwheelTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.crank.HandCrankTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.crank.ValveHandleTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.crusher.CrushingWheelTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.deployer.DeployerTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.drill.MechanicalDrillTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.encased.EncasedCogwheelTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.encased.EncasedShaftTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.fan.EncasedFanTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.flywheel.FlywheelTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.gauge.GaugeTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.gearbox.GearboxTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.motor.CreativeMotorTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.saw.MechanicalSawTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.sequencer.SequencedGearshiftTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.shaft.ShaftTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.speedController.SpeedControllerTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.steam.PoweredShaftTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.transmission.SplitShaftTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.turntable.TurntableTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.waterwheel.LargeWaterWheelTileEntity;
import com.cogwork.cogworkbridge.content.kinetics.waterwheel.WaterWheelTileEntity;
import com.cogwork.cogworkbridge.content.logistics.arm.MechanicalArmTileEntity;
import com.cogwork.cogworkbridge.content.logistics.belt.BeltTileEntity;
import com.cogwork.cogworkbridge.content.logistics.ejector.EjectorTileEntity;
import com.cogwork.cogworkbridge.content.processing.crafter.MechanicalCrafterTileEntity;
import com.cogwork.cogworkbridge.content.processing.millstone.MillstoneTileEntity;
import com.cogwork.cogworkbridge.content.processing.mixer.MechanicalMixerTileEntity;
import com.cogwork.cogworkbridge.content.processing.press.MechanicalPressTileEntity;
import com.cogwork.cogworkbridge.kinetic.KineticTileEntity;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.EnumFacing;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KineticStressTest {
    @Test void relaysTransmitSpeedWithoutAddingStress() {
        Bootstrap.register();
        for (KineticTileEntity relay : new KineticTileEntity[]{
                new ShaftTileEntity(),
                new EncasedShaftTileEntity(),
                new CogwheelTileEntity(),
                new EncasedCogwheelTileEntity(),
                new GearboxTileEntity(),
                new SplitShaftTileEntity(),
                new ChainDriveTileEntity(),
                new BeltTileEntity(),
                new FlywheelTileEntity(),
                new SpeedControllerTileEntity(),
                new SequencedGearshiftTileEntity(),
                new GaugeTileEntity(),
                new GantryShaftTileEntity(),
                new GantryCarriageTileEntity(),
                new FluidValveTileEntity(),
                new DisplayBoardTileEntity()}) {
            for (float rpm : new float[]{64F, -256F, 0F}) {
                relay.applyNetworkSpeed(rpm, EnumFacing.Axis.Y);
                assertEquals(rpm, relay.getSpeed());
                assertEquals(0F, relay.stressForNetwork(), relay.getClass().getSimpleName());
            }
        }
    }

    @Test void defaultStressMatchesCreate() {
        Bootstrap.register();
        checkStress(new WindmillBearingTileEntity(), 0F);
        checkStress(new PoweredShaftTileEntity(), 0F);
        checkStress(new ValveHandleTileEntity(), 0F);
        checkStress(new HandCrankTileEntity(), 0F);
        checkStress(new CreativeMotorTileEntity(), 0F);
        checkStress(new WaterWheelTileEntity(), 0F);
        checkStress(new LargeWaterWheelTileEntity(), 0F);
        checkStress(new ChainConveyorTileEntity(), 1F);
        checkStress(new CuckooClockTileEntity(), 1F);
        checkStress(new MechanicalArmTileEntity(), 2F);
        checkStress(new MechanicalCrafterTileEntity(), 2F);
        checkStress(new EjectorTileEntity(), 2F);
        checkStress(new EncasedFanTileEntity(), 2F);
        checkStress(new BacktankTileEntity(), 4F);
        checkStress(new HosePulleyTileEntity(), 4F);
        checkStress(new TurntableTileEntity(), 4F);
        checkStress(new MechanicalBearingTileEntity(), 4F);
        checkStress(new ClockworkBearingTileEntity(), 4F);
        checkStress(new MechanicalPistonTileEntity(), 4F);
        checkStress(new MechanicalDrillTileEntity(), 4F);
        checkStress(new MechanicalSawTileEntity(), 4F);
        checkStress(new DeployerTileEntity(), 4F);
        checkStress(new MechanicalMixerTileEntity(), 4F);
        checkStress(new MillstoneTileEntity(), 4F);
        checkStress(new MechanicalPumpTileEntity(), 4F);
        checkStress(new RopePulleyTileEntity(), 4F);
        checkStress(new ElevatorPulleyTileEntity(), 4F);
        checkStress(new CrushingWheelTileEntity(), 8F);
        checkStress(new MechanicalPressTileEntity(), 8F);
    }

    private static void checkStress(KineticTileEntity tile, float impact) {
        for (float rpm : new float[]{64F, -256F, 0F}) {
            tile.applyNetworkSpeed(rpm, EnumFacing.Axis.Y);
            assertEquals(impact * Math.abs(rpm), tile.stressForNetwork(), tile.getClass().getSimpleName());
        }
    }
}
