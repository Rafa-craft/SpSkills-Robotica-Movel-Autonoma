
package frc.robot.commands.DriveCommands;

import java.util.ArrayList;
import java.util.List;

import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.geometry.Pose2d;
import edu.wpi.first.wpilibj.geometry.Rotation2d;
import edu.wpi.first.wpilibj.geometry.Translation2d;
import edu.wpi.first.wpilibj.trajectory.TrapezoidProfile;
import edu.wpi.first.wpilibj2.command.CommandBase;

import frc.robot.Constants.AutoConstants;
import frc.robot.Constants.LidarConstants;
import frc.robot.subsystems.LidarSubsystem;
import frc.robot.subsystems.OmnidriveSubsystem;

public class DriveToPointAvoidCommand extends CommandBase {

        private final OmnidriveSubsystem drive;
        private final LidarSubsystem lidar;
        private final Translation2d target;

        private Rotation2d targetHeading = new Rotation2d();

        // Estado do desvio
        private boolean avoiding = false;

        // +1 = esquerda da trajetória
        // -1 = direita da trajetória
        private double dodgeSide = 1.0;

        // Direção lateral escolhida, fixa no referencial do campo
        private Translation2d dodgeDirection = new Translation2d();

        // Posição em que o desvio começou
        private Translation2d avoidanceStartPosition = new Translation2d();

        // Quantidade de ciclos consecutivos com caminho livre
        private int clearCycles = 0;
        // Rota temporária para contornar o obstáculo
        private List<Translation2d> detourWaypoints = new ArrayList<>();
        private int currentWaypointIndex = 0;
        private boolean detourPlanned = false;
        // Perfil trapezoidal para suavizar aceleração e frenagem
        private TrapezoidProfile profile;
        private TrapezoidProfile.State goalState;
        private TrapezoidProfile.State initialState;
        private final Timer profileTimer = new Timer();

        // Velocidade máxima real da base em m/s (para converter o perfil de m/s para
        // fração 0..1)
        private static final double kMaxLinearSpeedMetersPerSec = 0.52; // (100 RPM * pi * 0.10m) / 60

        public DriveToPointAvoidCommand(
            OmnidriveSubsystem drive,
            LidarSubsystem lidar,
            Translation2d target) {

        this.drive = drive;
        this.lidar = lidar;
        this.target = target;

        addRequirements(drive);
    }

    @Override
    public void initialize() {
        drive.setLedStopped(false);
        drive.setLedRunning(true);
        targetHeading = drive.getPose().getRotation();

        avoiding = false;
        dodgeSide = 1.0;
        dodgeDirection = new Translation2d();
        avoidanceStartPosition = new Translation2d();
        clearCycles = 0;
        detourWaypoints.clear();
        currentWaypointIndex = 0;
        detourPlanned = false;
        

        lidar.startScan();

        // --- CONFIGURAÇÃO DO TRAPEZOID PROFILE ---
        double initialDistance = target.minus(drive.getPose().getTranslation()).getNorm();

        // Constraints: (Velocidade Máxima em m/s, Aceleração Máxima em m/s²)
        TrapezoidProfile.Constraints constraints = new TrapezoidProfile.Constraints(
                AutoConstants.kDriveSpeed * kMaxLinearSpeedMetersPerSec, 
                0.40 // Aceleração máxima em m/s² (ajuste conforme a aderência das rodas omni)
        );

        // Começa parado na distância inicial e termina parado (velocidade = 0) na distância 0
        initialState = new TrapezoidProfile.State(initialDistance, 0.0);
        goalState = new TrapezoidProfile.State(0.0, 0.0);
        profile = new TrapezoidProfile(constraints, goalState, initialState);

        profileTimer.reset();
        profileTimer.start();
    }


    @Override
    public void execute() {

        Pose2d pose = drive.getPose();

        Translation2d activeTarget =
        detourPlanned
        ? detourWaypoints.get(currentWaypointIndex)
        : target;

        // Vetor até o destino
        Translation2d error =
                activeTarget.minus(pose.getTranslation());

        double distance = error.getNorm();

        if (distance <= 1e-6) {
            drive.stop();
            return;
        }

        // Sem dados confiáveis do LiDAR, não movimenta
        if (!lidar.hasScanData()) {
            drive.stop();
            return;
        }

        // Direção unitária do destino no campo
        Translation2d goalDir = error.div(distance);

               // --- VELOCIDADE PELO TRAPEZOID PROFILE ---
        // Calcula o estado ideal (posição e velocidade) para o tempo atual
        TrapezoidProfile.State setpoint = profile.calculate(profileTimer.get());

        // A velocidade do setpoint vem negativa (pois a distância diminui de initialDistance -> 0),
        // então pegamos o módulo e convertemos de m/s para fração (0.0 a 1.0)
        double profileSpeedFraction = Math.abs(setpoint.velocity) / kMaxLinearSpeedMetersPerSec;

        // Soma uma pequena correção proporcional caso o desvio do LiDAR tenha atrasado o robô
        double positionError = distance - setpoint.position;
        double speed = profileSpeedFraction + (positionError * AutoConstants.kTranslationP);

        // Garante os limites mínimo e máximo
        speed = Math.min(speed, AutoConstants.kDriveSpeed);
        speed = Math.max(speed, AutoConstants.kMinDriveSpeed);


        /*
         * Converte a direção do destino para o referencial do robô
         * e encontra o ângulo correspondente no LiDAR.
         *
         * Convenção confirmada:
         * 0 graus   = esquerda
         * 90 graus  = frente
         * 180 graus = direita
         * 270 graus = trás
         */
        double lidarCenterAngle =
                getLidarAngleForFieldDirection(
                        goalDir,
                        pose.getRotation()
                );

        // Detecta obstáculos na direção da trajetória
        double frontDistance =
                lidar.getMinimumDistanceInSector(
                        lidarCenterAngle,
                        LidarConstants.kFrontSectorHalfAngleDegrees
                );

        // Leitura insuficiente: condição segura é parar
        if (frontDistance < 0.0) {
            drive.stop();
            return;
        }

        /*
         * ETAPA 1:
         * Se ainda não estiver desviando e encontrar um obstáculo,
         * escolhe o lado mais livre.
         */
        if (!avoiding &&
            frontDistance < LidarConstants.kDecisionDistanceMeters) {

            boolean sideChosen = chooseDodgeSide(
                    lidarCenterAngle,
                    goalDir,
                    pose
            );

            if (!sideChosen) {
                // Não existe passagem lateral suficientemente segura
                drive.stop();
                return;
            }
        }

        // Movimento normal: direção do destino
        Translation2d velocity = goalDir.times(speed);

        /*
         * ETAPA 2:
         * Mantém o lado escolhido até o obstáculo ser ultrapassado.
         */
        if (avoiding) {

            // Progresso lateral realizado desde o início da manobra
            double lateralProgress =
                getLateralProgress(pose.getTranslation());
        
            /*
             * O obstáculo deve estar no lado contrário
             * ao lado escolhido para o desvio.
             *
             * dodgeSide:
             * +1 = esquerda
             * -1 = direita
             */
            double obstacleSideCenter = normalizeDegrees(
                lidarCenterAngle +
                dodgeSide *
                LidarConstants.kSideSectorCenterOffsetDegrees
            );
        
            double obstacleSideDistance =
                lidar.getMinimumDistanceInSector(
                    obstacleSideCenter,
                    LidarConstants.kSideSectorHalfAngleDegrees
                );
        
            // Verifica se o caminho à frente está livre
            boolean frontClear =
                frontDistance >=
                LidarConstants.kObstacleReleaseDistanceMeters;
        
            // Verifica se a lateral do robô já passou pelo obstáculo
            boolean sideClear =
                obstacleSideDistance >=
                LidarConstants.kSideReleaseDistanceMeters;
        
            // Ambas as condições devem ser verdadeiras
            if (lateralProgress >= LidarConstants.kMinSidestepMeters
                && frontClear
                && sideClear) {
        
                clearCycles++;
        
            } else {
        
                clearCycles = 0;
            }
        
            // Finaliza somente depois de vários ciclos seguros
            if (clearCycles >= LidarConstants.kClearCycles) {
        
                avoiding = false;
                clearCycles = 0;
        
            } else {
        
                // Se não conseguiu ultrapassar o obstáculo
                // dentro do deslocamento máximo, para por segurança.
                if (lateralProgress >=
                        LidarConstants.kMaxSidestepMeters) {
        
                    drive.stop();
                    return;
                }
        
                // Reduz a velocidade de avanço durante o desvio
                double forwardSpeed = Math.min(
                    speed,
                    AutoConstants.kDriveSpeed * 0.55
                );
        
                // Mantém o deslocamento lateral até liberar a passagem
                double lateralSpeed = Math.min(
                    LidarConstants.kSidestepSpeed,
                    speed * 0.75
                );
        
                velocity =
                    goalDir.times(forwardSpeed)
                    .plus(dodgeDirection.times(lateralSpeed));
            }
        }

        /*
         * ETAPA 3:
         * Repulsão como proteção contra colisões.
         *
         * Não é desligada perto do destino.
         */
        Translation2d repulsion =
                lidar.getRepulsionVector(
                        LidarConstants.kSafeDistanceMeters
                ).rotateBy(pose.getRotation());

        velocity = velocity.plus(
                repulsion.times(
                        LidarConstants.kAvoidGain *
                        AutoConstants.kDriveSpeed
                )
        );

        // Limita a velocidade total
        double norm = velocity.getNorm();

        if (norm > AutoConstants.kDriveSpeed) {
            velocity = velocity.times(
                    AutoConstants.kDriveSpeed / norm
            );
        }

        // Mantém o rumo original do robô
        double headingError =targetHeading.minus(pose.getRotation()).getDegrees();
        double turn =
                headingError * AutoConstants.kHeadingP;

        turn = Math.max(-AutoConstants.kMaxTurnOutput,
               Math.min(AutoConstants.kMaxTurnOutput,turn));

        drive.driveFieldOriented(
                velocity.getX(),
                velocity.getY(),
                turn);
    }

    /**
     * Escolhe o lado com mais espaço livre.
     *
     * @return true se encontrou uma passagem viável
     */
    private boolean chooseDodgeSide(
            double lidarCenterAngle,
            Translation2d goalDir,
            Pose2d pose) {

        // Ângulo do setor à esquerda da trajetória
        double leftCenter = normalizeDegrees(
                lidarCenterAngle -
                LidarConstants.kSideSectorCenterOffsetDegrees
        );

        // Ângulo do setor à direita da trajetória
        double rightCenter = normalizeDegrees(
                lidarCenterAngle +
                LidarConstants.kSideSectorCenterOffsetDegrees
        );

        double leftMinimum =
                lidar.getMinimumDistanceInSector(
                        leftCenter,
                        LidarConstants.kSideSectorHalfAngleDegrees
                );

        double rightMinimum =
                lidar.getMinimumDistanceInSector(
                        rightCenter,
                        LidarConstants.kSideSectorHalfAngleDegrees
                );

        double leftAverage =
                lidar.getAverageDistanceInSector(
                        leftCenter,
                        LidarConstants.kSideSectorHalfAngleDegrees
                );

        double rightAverage =
                lidar.getAverageDistanceInSector(
                        rightCenter,
                        LidarConstants.kSideSectorHalfAngleDegrees
                );

        // Um setor sem dados suficientes nunca é considerado passagem livre
        boolean leftSafe =
                leftMinimum >=
                LidarConstants.kMinimumSideClearanceMeters &&
                leftAverage >= 0.0;

        boolean rightSafe =
                rightMinimum >=
                LidarConstants.kMinimumSideClearanceMeters &&
                rightAverage >= 0.0;

        // Os dois lados estão bloqueados ou sem dados confiáveis
        if (!leftSafe && !rightSafe) {
            return false;
        }

        // Escolhe o lado com maior distância média
        if (leftSafe && rightSafe) {

            dodgeSide = (leftAverage >= rightAverage)
                    ? 1.0
                    : -1.0;

        } else if (leftSafe) {

            dodgeSide = 1.0;

        } else {

            dodgeSide = -1.0;
        }

        /*
         * Perpendicular à direção do destino.
         *
         * +1 = esquerda
         * -1 = direita
         */
        Translation2d perpendicular =
                new Translation2d(
                        -goalDir.getY(),
                        goalDir.getX()
                );

        dodgeDirection =
                perpendicular.times(dodgeSide);

        // Guarda a posição inicial da manobra
        avoidanceStartPosition =
                pose.getTranslation();

        avoiding = true;
        clearCycles = 0;

        return true;
    }

    /**
     * Mede o deslocamento já realizado no lado escolhido.
     */
    private double getLateralProgress(Translation2d currentPosition) {

        double dx =
                currentPosition.getX() -
                avoidanceStartPosition.getX();

        double dy =
                currentPosition.getY() -
                avoidanceStartPosition.getY();

        return dx * dodgeDirection.getX()
                + dy * dodgeDirection.getY();
    }

    /**
     * Converte uma direção do campo para o ângulo correspondente
     * no referencial angular do LiDAR.
     */
    private double getLidarAngleForFieldDirection(
            Translation2d fieldDirection,
            Rotation2d robotHeading) {

        Translation2d robotDirection =
                fieldDirection.rotateBy(
                        new Rotation2d(
                                -robotHeading.getRadians()
                        )
                );

        double robotAngleDegrees =
                Math.toDegrees(
                        Math.atan2(
                                robotDirection.getY(),
                                robotDirection.getX()
                        )
                );

        return normalizeDegrees(
                90.0 - robotAngleDegrees
        );
    }

    /**
     * Normaliza ângulos para 0 a 359 graus.
     */
    private double normalizeDegrees(double angle) {

        double normalized = angle % 360.0;

        if (normalized < 0.0) {
            normalized += 360.0;
        }

        return normalized;
    }

    @Override
    public boolean isFinished() {

        return target.minus(
                drive.getPose().getTranslation()
        ).getNorm() <= AutoConstants.kPositionTolerance;
    }

    @Override
    public void end(boolean interrupted) {

        drive.stop();
    }
}
