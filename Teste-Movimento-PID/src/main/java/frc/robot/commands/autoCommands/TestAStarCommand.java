
package frc.robot.commands.autoCommands;

import java.util.List;

import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.InstantCommand;
import edu.wpi.first.wpilibj2.command.SequentialCommandGroup;

import frc.robot.Constants.ArenaConstants;
import frc.robot.navigation.ArenaMap;
import frc.robot.navigation.AStarPathPlanner;
import frc.robot.navigation.AStarPathPlanner.Waypoint;
import frc.robot.subsystems.LidarSubsystem;
import frc.robot.subsystems.OmnidriveSubsystem;

public class TestAStarCommand extends SequentialCommandGroup {

    private static final double CLEARANCE = 0.23;

    public TestAStarCommand(
            OmnidriveSubsystem drive,
            LidarSubsystem lidar,
            ArenaMap arenaMap) {

        addCommands(

            new InstantCommand(() -> {
                drive.stop();

                SmartDashboard.putNumberArray(
                    "ArenaMap/PathX", new double[0]);

                SmartDashboard.putNumberArray(
                    "ArenaMap/PathY", new double[0]);

                SmartDashboard.putString(
                    "ArenaMap/PathStatus", "Mapeando");
            }, drive),

            new BuildArenaMapCommand(
                drive, lidar, arenaMap
            ),

            new InstantCommand(() -> {

                drive.stop();

                AStarPathPlanner planner =
                    new AStarPathPlanner(arenaMap, CLEARANCE);

                double startX = drive.getPose().getTranslation().getX();
                double startY = drive.getPose().getTranslation().getY();

                double targetX = ArenaConstants.kPointAX;
                double targetY = ArenaConstants.kPointAY;

                SmartDashboard.putNumber(
                    "ArenaMap/RobotX", startX);

                SmartDashboard.putNumber(
                    "ArenaMap/RobotY", startY);

                SmartDashboard.putNumber(
                    "ArenaMap/TargetX", targetX);

                SmartDashboard.putNumber(
                    "ArenaMap/TargetY", targetY);

                List<Waypoint> path = planner.plan(
                    startX, startY,
                    targetX, targetY
                );

                if (path.isEmpty()) {

                    SmartDashboard.putString(
                        "ArenaMap/PathStatus",
                        "Nenhuma rota segura encontrada"
                    );

                    SmartDashboard.putNumber(
                        "ArenaMap/WaypointCount", 0);

                    System.out.println("A*: Rota nao encontrada");

                    return;
                }

                double[] pathX = new double[path.size() + 1];
                double[] pathY = new double[path.size() + 1];

                pathX[0] = startX;
                pathY[0] = startY;

                for (int i = 0; i < path.size(); i++) {

                    Waypoint point = path.get(i);

                    pathX[i + 1] = point.x;
                    pathY[i + 1] = point.y;

                    System.out.println(
                        "Waypoint " + i +
                        ": X = " + point.x +
                        " Y = " + point.y
                    );
                }

                SmartDashboard.putNumberArray(
                    "ArenaMap/PathX", pathX);

                SmartDashboard.putNumberArray(
                    "ArenaMap/PathY", pathY);

                SmartDashboard.putNumber(
                    "ArenaMap/WaypointCount", path.size());

                SmartDashboard.putString(
                    "ArenaMap/PathStatus", "Rota encontrada");

            }, drive)

        );
    }
}
