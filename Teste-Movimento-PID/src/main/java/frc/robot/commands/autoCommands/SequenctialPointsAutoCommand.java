package frc.robot.commands.autoCommands;

import edu.wpi.first.wpilibj.geometry.Pose2d;
import edu.wpi.first.wpilibj.geometry.Rotation2d;
import edu.wpi.first.wpilibj.geometry.Translation2d;
import edu.wpi.first.wpilibj2.command.Command;
import edu.wpi.first.wpilibj2.command.InstantCommand;
import edu.wpi.first.wpilibj2.command.ParallelCommandGroup;
import edu.wpi.first.wpilibj2.command.RunCommand;
import edu.wpi.first.wpilibj2.command.SequentialCommandGroup;
import frc.robot.Constants.ArenaConstants;
import frc.robot.Constants.AutoConstants;
import frc.robot.commands.DriveCommands.*;
import frc.robot.subsystems.ControlPanelSubsystem;
import frc.robot.subsystems.LidarSubsystem;
import frc.robot.subsystems.OmnidriveSubsystem;

/**
 * Autonomo de exemplo: passa por tres coordenadas da arena, parando
 * {@link AutoConstants#kWaypointPauseSeconds} segundo em cada uma.
 *
 * <p>As coordenadas sao HIPOTETICAS - troque os valores de {@link #WAYPOINTS}
 * pelos pontos reais da arena. Elas sao medidas a partir do ponto onde o robo
 * comeca o autonomo, que o primeiro comando do grupo declara como a origem
 * (0, 0) com a frente do robo apontando para +x:
 *
 * <pre>
 *   Visto de cima, na convencao do deck do Lab 9: +x (frente) para o alto
 *   da folha e +y (esquerda) para a esquerda.
 *
 *   P3 (1.80, 0.80) *                           +x
 *                   |                            ^
 *                   |                            |
 *   P2 (1.00, 0.80) *----------* P1 (1.00, 0.00) |
 *                              |         +y &lt;----+
 *                              |
 *                              * inicio (0, 0)
 * </pre>
 *
 * <p>O robo nao gira em nenhum momento: ele anda de lado entre os pontos, que e
 * o ganho de ter 3 rodas omni. Cada perna tem timeout de seguranca - se o robo
 * travar contra alguma coisa, o grupo segue para o ponto seguinte em vez de
 * ficar empurrando.
 */
public class SequenctialPointsAutoCommand extends SequentialCommandGroup
{
    /**
     * Pontos do trajeto, em metros, no referencial do campo
     * (+x = frente, +y = esquerda). Valores de exemplo: ajuste para a arena.
     */
    private static final Translation2d[] WAYPOINTS =
    {
      // Alterar por Posições ABCD
      new Translation2d(ArenaConstants.kPointDX, ArenaConstants.kPointDY),
      new Translation2d(ArenaConstants.kPointBX, ArenaConstants.kPointBY),
      new Translation2d(ArenaConstants.kPointAX, ArenaConstants.kPointAY),
      new Translation2d(ArenaConstants.kPointCX, ArenaConstants.kPointCY),
      new Translation2d(ArenaConstants.kPointAX, ArenaConstants.kPointAY),
      new Translation2d(ArenaConstants.kPointBX, ArenaConstants.kPointBY)
    };

    public SequenctialPointsAutoCommand(OmnidriveSubsystem drive, LidarSubsystem lidar, ControlPanelSubsystem controlPanelSubsystem)
    {
        // Ancora a odometria: a posicao atual passa a ser a origem do campo e o
        // rumo atual passa a ser 0 grau. Sem isso as coordenadas abaixo seriam
        // medidas a partir de onde o robo foi ligado, nao de onde ele esta
        // agora. Usa resetOdometry (nao resetHeading) de proposito: mexer na
        
        addCommands( new InstantCommand(() ->
        {
            lidar.startScan();
            drive.resetPose(startPose());}));

        for (int i = 0; i < WAYPOINTS.length; i++)
        {
            addCommands(leg(drive,lidar, WAYPOINTS[i]));

            // Pausa em cada ponto, inclusive no ultimo: da tempo de ler a pose
            // no dashboard e conferir se o robo chegou onde devia
            addCommands(pause(drive));
            
        }

        addCommands(new InstantCommand(drive::stop, drive));
    }

    /**
     * Parada em cima do ponto. Precisa exigir o subsystem (segundo argumento do
     * RunCommand): um WaitCommand puro nao "segura" a tracao, e durante a pausa
     * o default command do drive - o joystick - voltaria a mandar nas rodas.
     */
    private static Command pause(OmnidriveSubsystem drive)
    {
        return new  RunCommand(drive::stop, drive);
    }

    /**
     * Uma perna do trajeto, com a rede de seguranca de tempo.
     */
    private static Command leg(OmnidriveSubsystem drive, LidarSubsystem lidar, Translation2d point)
    {
        return new DriveToPointAvoidCommand(drive, lidar, point).withTimeout(AutoConstants.kWaypointTimeoutSeconds);
    }

    private static Pose2d startPose()
    {
        return new Pose2d(ArenaConstants.kStartX,
                          ArenaConstants.kStartY,
                          Rotation2d.fromDegrees(ArenaConstants.kStartHeadingDegrees));
    }
}
