package frc.robot.commands.OMScommands;

import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.trajectory.TrapezoidProfile;
import edu.wpi.first.wpilibj2.command.CommandBase;
import edu.wpi.first.wpiutil.math.MathUtil;
import frc.robot.Constants.OMSConstants;
import frc.robot.subsystems.OMSsubsystem;;

public class MoveElevatorCommand extends CommandBase {
    private final OMSsubsystem elevator;
    private final double targetHeightMeters;

    private TrapezoidProfile profile;
    private final Timer timer = new Timer();

    /**
     * Move o elevador suavemente até a altura desejada e mantém a posição.
     *
     * @param elevator           subsistema do elevador
     * @param targetHeightMeters altura alvo em metros
     */
    public MoveElevatorCommand(OMSsubsystem elevator, double targetHeightMeters) {
        this.elevator = elevator;
        // Garante que o alvo nunca ultrapasse os limites físicos seguros
        this.targetHeightMeters = MathUtil.clamp(
            targetHeightMeters,
            OMSConstants.kMinHeightMeters,
            OMSConstants.kMaxHeightMeters
        );

        addRequirements(elevator);
    }

    @Override
    public void initialize() {
        TrapezoidProfile.Constraints constraints = new TrapezoidProfile.Constraints(
            OMSConstants.kMaxVelocityMetersPerSec,
            OMSConstants.kMaxAccelerationMetersPerSecSq
        );

        // Começa na altura atual (parado) e termina na altura alvo (parado)
        TrapezoidProfile.State initialState = new TrapezoidProfile.State(elevator.getHeightMeters(), 0.0);
        TrapezoidProfile.State goalState = new TrapezoidProfile.State(targetHeightMeters, 0.0);

        profile = new TrapezoidProfile(constraints, goalState, initialState);

        timer.reset();
        timer.start();
    }

    @Override
    public void execute() {
        // Calcula a altura intermediária ideal para este instante
        TrapezoidProfile.State setpoint = profile.calculate(timer.get());

        // Envia a altura intermediária para o PID + kG do subsistema
        elevator.setTargetHeight(setpoint.position);
    }

    @Override
    public boolean isFinished() {
        // Termina quando o perfil acabou E o elevador chegou dentro da tolerância
        boolean profileFinished = profile.isFinished(timer.get());
        boolean withinTolerance = Math.abs(targetHeightMeters - elevator.getHeightMeters()) 
                                  <= OMSConstants.kHeightToleranceMeters;

        return profileFinished && withinTolerance;
    }

    @Override
    public void end(boolean interrupted) {
        timer.stop();
        // Nota: não chamamos elevator.stop() aqui se quisermos que o DefaultCommand
        // continue segurando a altura contra a gravidade!
    }
}
