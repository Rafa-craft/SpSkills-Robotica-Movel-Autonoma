/*----------------------------------------------------------------------------*/
/* Copyright (c) 2018-2019 FIRST. All Rights Reserved.                        */
/* Open Source Software - may be modified and shared by FRC teams. The code   */
/* must be accompanied by the FIRST BSD license file in the root directory of */
/* the project.                                                               */
/*----------------------------------------------------------------------------*/

package frc.robot;

import com.studica.frc.Titan;

import edu.wpi.first.wpilibj.GenericHID;
import edu.wpi.first.wpilibj.Joystick;
import edu.wpi.first.wpilibj.XboxController;
import edu.wpi.first.wpilibj.geometry.Pose2d;
import edu.wpi.first.wpilibj.geometry.Rotation2d;
import edu.wpi.first.wpilibj.geometry.Translation2d;
import edu.wpi.first.wpilibj.smartdashboard.SendableChooser;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.Command;
import edu.wpi.first.wpilibj2.command.CommandBase;
import edu.wpi.first.wpilibj2.command.CommandGroupBase;
import edu.wpi.first.wpilibj2.command.InstantCommand;
import edu.wpi.first.wpilibj2.command.RunCommand;
import edu.wpi.first.wpilibj2.command.SequentialCommandGroup;
import edu.wpi.first.wpilibj2.command.button.JoystickButton;
import edu.wpi.first.wpilibj2.command.button.Trigger;
import frc.robot.Constants.ArenaConstants;
import frc.robot.Constants.OIConstants;
import frc.robot.Constants.PanelConstants;
import frc.robot.commands.DriveCommands.*;
//import frc.robot.commands.AligmentToWallCmd;
import frc.robot.commands.autoCommands.*;
import frc.robot.navigation.ArenaMap;
import frc.robot.subsystems.ControlPanelSubsystem;
import frc.robot.subsystems.LidarSubsystem;
import frc.robot.subsystems.OMSsubsystem;
import frc.robot.subsystems.OmnidriveSubsystem;
//import sun.security.util.DisabledAlgorithmConstraints;


/**
 * This class is where the bulk of the robot should be declared.  Since Command-based is a
 * "declarative" paradigm, very little robot logic should actually be handled in the {@link Robot}
 * periodic methods (other than the scheduler calls).  Instead, the structure of the robot
 * (including subsystems, commands, and button mappings) should be declared here.
 */
public class RobotContainer 
{
  private final Titan titan = new Titan(Constants.kTitanCanId);

  // The robot's subsystems and commands are defined here...
  private final OmnidriveSubsystem driveSubsystem = new OmnidriveSubsystem(titan);

  private final OMSsubsystem omSsubsystem = new OMSsubsystem(titan);

  private final LidarSubsystem lidarSubsystem = new LidarSubsystem();

  private final Joystick joystick = new Joystick(OIConstants.kJoystickPort);
  
  public  ControlPanelSubsystem controlPanelSubsystem;

  //Declare all commands here
  private final DriveDistanceCommand driveDistanceCommand = new DriveDistanceCommand(driveSubsystem,0.0,  0.0, 0.0);

  private final SquareAutoCommand squareAutoCommand = new SquareAutoCommand(driveSubsystem);

  private final BlinkLed blinkLed;

  private final ArenaMap arenaMap = new ArenaMap();
  //private final SequenctialPointsAutoCommand sequenctialPointsAutoCommand = new SequenctialPointsAutoCommand(driveSubsystem, lidarSubsystem, controlPanelSubsystem);

  
  //private final AligmentToWallCmd aligmentToWallCmd = new AligmentToWallCmd(lidarSubsystem, driveSubsystem);

  private final SendableChooser<Command> autoChooser;
  
  /**
   * The container for the robot.  Contains subsystems, OI devices, and commands.
   */
  public RobotContainer() 
  {
    
    controlPanelSubsystem = new ControlPanelSubsystem();
    // Configure the button bindings
    blinkLed = new BlinkLed(driveSubsystem);

    autoChooser = new SendableChooser<>();
    
    configureButtonBindings();
    
    configureDefaultCommands();
    
  }
  /*  
     * Zona morta com reescalonamento: abaixo do limiar devolve 0, acima disso
    * o valor volta a variar de 0 ate 1 (sem degrau na saida do joystick).
     *
    * @param value    leitura bruta do eixo (-1.0 a 1.0)
   * @param deadband largura da zona morta (0.0 a 1.0)
   * @return valor filtrado e reescalonado

  private static double applyDeadband(double value, double deadband) 
  {
    if (Math.abs(value) > deadband) 
    {
      return (value - Math.copySign(deadband, value)) / (1.0 - deadband);
    }
    return 0.0;
  } 
  */

  /**
   * Use this method to define your button->command mappings.  Buttons can be created by
   * instantiating a {@link GenericHID} or one of its subclasses ({@link
   * edu.wpi.first.wpilibj.Joystick} or {@link XboxController}), and then passing it to a
   * {@link edu.wpi.first.wpilibj2.command.button.JoystickButton}.
   */
  private void configureButtonBindings()
  {
    /*********************
     * chooserAuto setup *
     *********************/
    // Add options to the chooser
    // -> chooserAuto.addOption("Auto1Piece", auto1Piece);
    // Add to choices to smart dashboard
    SmartDashboard.putData("Autonomous", autoChooser);
    
    // Autonomous Default option- Padrão é nenhum
    autoChooser.setDefaultOption("Autonomous None", new InstantCommand());
    
    // Gatilho do joystick: zera a referencia de campo (heading atual vira 0 graus)
    //new JoystickButton(joystick, OIConstants.kResetGyroButton).whenPressed(new InstantCommand(driveSubsystem::resetHeading));
    //JoystickButton ligaMotorDrive = new JoystickButton(joystick, XboxController.Button.kBumperRight.value);
   

    
    //ligaMotorDrive.whenPressed(new RunCommand(()-> lidarSubsystem.startScan(), lidarSubsystem));
    // autoChooser.addOption("Turn", new AligmentToWallCmd(lidarSubsystem, driveSubsystem));
     autoChooser.addOption("Auto 1", new DriveDistanceCommand(driveSubsystem, 1, -1, 0.2));
     autoChooser.addOption("Auto 2", new SquareAutoCommand(driveSubsystem));
     autoChooser.addOption("Auto 3 - 3 coordenadas", new WaypointAutoCommand(driveSubsystem, lidarSubsystem));
     autoChooser.addOption("Auto 4 - sorteio A/B/C/D", new RandomPointsAutoCommand(driveSubsystem, lidarSubsystem));
     autoChooser.addOption("Teste - Mapeamento LiDAR",new BuildArenaMapCommand(driveSubsystem,lidarSubsystem,arenaMap));
    // autoChooser.addOption("Auto 5 - sequencia A/B/C/D", new SequenctialPointsAutoCommand(driveSubsystem, lidarSubsystem, controlPanelSubsystem));
    
    //Gatilhos dos botões do painel, start, reset, stop e e-stop
    //new Trigger(()-> controlPanelSubsystem.getStartButton()).whenActive(new RunCommand(() -> driveSubsystem.driveFieldOriented( 0, 0.0, 0.4), driveSubsystem));
    new Trigger(()-> controlPanelSubsystem.getStartButton()).whenActive(new SequentialCommandGroup(

      new InstantCommand(() -> {
          driveSubsystem.stop();

          driveSubsystem.resetHeading();

          driveSubsystem.resetPose(
              new Pose2d(
                ArenaConstants.kStartX,
                ArenaConstants.kStartY,
                  new Rotation2d(ArenaConstants.kStartHeadingDegrees)));

          arenaMap.clearLidarEvidence();

      }, driveSubsystem),

      new FollowPathCommand(
          driveSubsystem,
          lidarSubsystem,
          arenaMap,
          new Translation2d(ArenaConstants.kStartX+ 1.30, ArenaConstants.kStartY),
          0.23,
          true
      )
  ));
    new Trigger(()-> controlPanelSubsystem.getStopButton()).whenActive(new InstantCommand(() -> driveSubsystem.resetHeading(), driveSubsystem));
  

  }



  //Onde configuramos o que o robô ira fazer se nenhum comando for chamado
  private void configureDefaultCommands() 
  {
    //controlPanelSubsystem.setDefaultCommand(new InstantCommand(() -> controlPanelSubsystem.setLeds(true, false), controlPanelSubsystem));
    driveSubsystem.setDefaultCommand(new RunCommand(()-> driveSubsystem.setLeds(false, true), driveSubsystem));
  }


  /**
   * Use this to pass the autonomous command to the main {@link Robot} class.
   *
   * @return the command to run in autonomous
   */
  public Command getAutonomousCommand() 
  {
    //Não pussui retorno pois o commando é executado quando o trigger é ativado
    return null;
  }
}